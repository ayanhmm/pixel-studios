package testsupport.runner.map;

import com.sun.jdi.AbsentInformationException;
import com.sun.jdi.Bootstrap;
import com.sun.jdi.Method;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.Connector;
import com.sun.jdi.connect.ListeningConnector;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.ClassPrepareEvent;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.event.VMDeathEvent;
import com.sun.jdi.event.VMDisconnectEvent;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.ClassPrepareRequest;
import com.sun.jdi.request.EventRequest;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.Writer;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Which studio source files each test group runs (src/test/run.sh --make-map uses it to write src/test/test-map/test-map.json).
 * Only for building the map, never part of the studio. It uses the JDK's own debugger interface (JDWP): while the map
 * is made, every java the tests start (the main test server and the extra ones some groups start) dials in to this
 * program, which puts a breakpoint on the first line of every method of every pixelstudios class and notes the method
 * (its source file and first line) the first time it runs during a group. That breakpoint then goes quiet until the
 * next group starts (the test runner says "GROUP name" on the control port before each group, "END" at the end).
 * Lambdas and anonymous classes count by their line, so the map maker can put them inside the method they are written in.
 *
 * java -cp <the test code> testsupport.runner.map.MapTracer jdwpPort controlPort out.tsv   →   lines "group<TAB>File.java<TAB>line<TAB>Class.method"
 */
public class MapTracer {
    static final Object LOCK = new Object();
    static final List<Traced> VMS = new CopyOnWriteArrayList<>();
    static String group = "_startup";
    static final Set<String> seen = new TreeSet<>();   // "group<TAB>file<TAB>line<TAB>method" since the last flush
    static Writer out;

    /** One java that dialled in, with its breakpoints. */
    static final class Traced {
        final VirtualMachine vm;
        final Map<BreakpointRequest, String> what = new HashMap<>();
        final Set<ReferenceType> armed = new HashSet<>();
        final List<BreakpointRequest> quiet = new ArrayList<>();
        Traced(VirtualMachine vm) { this.vm = vm; }

        void arm(ReferenceType rt) {
            if (!armed.add(rt) || rt.name().contains("$$Lambda")) return;   // a lambda's own class only calls its lambda$ method, which is armed
            String file;
            try { file = rt.sourceName(); } catch (AbsentInformationException none) { return; }
            for (Method m : rt.methods()) {
                if (m.isAbstract() || m.isNative() || m.location() == null || m.location().lineNumber() < 0) continue;
                BreakpointRequest b = vm.eventRequestManager().createBreakpointRequest(m.location());
                b.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
                b.enable();
                what.put(b, file + "\t" + m.location().lineNumber() + "\t" + rt.name().substring("pixelstudios.".length()) + "." + m.name());
            }
        }

        void hit(BreakpointRequest b, com.sun.jdi.ThreadReference th) {
            String w = what.get(b);
            if (w == null) return;
            // "_ready": the server is listening and the runner asks whether it is up; those requests are not start-up
            // work (left out of the map), but what the background threads started at start-up do meanwhile is
            seen.add((group.equals("_ready") && !isRequest(th) ? "_startup" : group) + "\t" + w);
            b.disable();
            quiet.add(b);
        }

        static boolean isRequest(com.sun.jdi.ThreadReference th) {
            try {
                if ("request".equals(th.name())) return true;
                for (com.sun.jdi.StackFrame f : th.frames()) if (f.location().declaringType().name().startsWith("sun.net.httpserver.")) return true;
            } catch (Exception e) { /* not sure: count it as start-up */ }
            return false;
        }

        void wake() {
            try { for (BreakpointRequest b : quiet) b.enable(); }
            catch (Exception gone) { /* that java has stopped */ }
            quiet.clear();
        }

        void run() {
            try {
                ClassPrepareRequest cp = vm.eventRequestManager().createClassPrepareRequest();
                cp.addClassFilter("pixelstudios.*");
                cp.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
                cp.enable();
                synchronized (LOCK) { for (ReferenceType rt : vm.allClasses()) if (rt.name().startsWith("pixelstudios.")) arm(rt); }
                vm.resume();
                while (true) {
                    EventSet es = vm.eventQueue().remove();
                    for (Event e : es) {
                        if (e instanceof ClassPrepareEvent p) { synchronized (LOCK) { arm(p.referenceType()); } }
                        else if (e instanceof BreakpointEvent b) { synchronized (LOCK) { hit((BreakpointRequest) b.request(), b.thread()); } }
                        else if (e instanceof VMDeathEvent || e instanceof VMDisconnectEvent) { VMS.remove(this); return; }
                    }
                    es.resume();
                }
            } catch (Exception gone) { VMS.remove(this); }
        }
    }

    public static void main(String[] args) throws Exception {
        int jdwp = Integer.parseInt(args[0]), control = Integer.parseInt(args[1]);
        out = Files.newBufferedWriter(Path.of(args[2]), StandardCharsets.UTF_8);
        ListeningConnector c = Bootstrap.virtualMachineManager().listeningConnectors().stream()
                .filter(x -> x.transport().name().equals("dt_socket")).findFirst().orElseThrow();
        Map<String, Connector.Argument> a = c.defaultArguments();
        a.get("port").setValue(String.valueOf(jdwp));
        if (a.containsKey("localAddress")) a.get("localAddress").setValue("127.0.0.1");
        c.startListening(a);
        Thread accept = new Thread(() -> {
            while (true) {
                try {
                    Traced t = new Traced(c.accept(a));
                    VMS.add(t);
                    Thread th = new Thread(t::run);
                    th.setDaemon(true);
                    th.start();
                } catch (Exception e) { /* the next one */ }
            }
        });
        accept.setDaemon(true);
        accept.start();
        System.out.println("LISTENING");
        System.out.flush();
        serve(new ServerSocket(control, 8, InetAddress.getLoopbackAddress()));
    }

    /** The control port: "GROUP name" writes what the group before ran and starts noting for this one; "END" finishes. */
    static void serve(ServerSocket cs) {
        while (true) {
            try (Socket s = cs.accept(); BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter w = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8)) {
                String line = in.readLine();
                if (line == null) continue;
                if (line.startsWith("GROUP ")) {
                    synchronized (LOCK) {
                        flush();
                        group = line.substring(6).strip();
                        for (Traced t : VMS) t.wake();
                    }
                    w.println("OK");
                } else if (line.equals("END")) {
                    synchronized (LOCK) { flush(); out.close(); }
                    w.println("OK");
                    w.flush();
                    System.exit(0);
                }
            } catch (Exception e) { /* the next one */ }
        }
    }

    static void flush() throws java.io.IOException {
        for (String f : seen) out.write(f + "\n");
        seen.clear();
        out.flush();
    }
}
