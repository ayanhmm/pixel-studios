package areas.review_fixes;

import helpers.Group;

import java.util.Map;

/** The review fixes groups. */
public final class ReviewFixesGroups {
    private ReviewFixesGroups() {}

    public static void register(Map<String, Group> groups) {
        groups.put("round4", Round4Tests::round4);
        groups.put("round5", Round4Tests::round5);
        groups.put("round_1130", Round1130Tests::round1130);
        groups.put("round_1130b", Round1130Tests::round1130b);
        groups.put("round_1130c", Round1130cTests::round1130c);
        groups.put("round_1130d", Round1130cTests::round1130d);
        groups.put("round_1130e", Round1130eTests::round1130e);
        groups.put("round_1130f", Round1130eTests::round1130f);
        groups.put("round_1130g", Round1130eTests::round1130g);
        groups.put("round_1130h", Round1130hTests::round1130h);
        groups.put("round_1130i", Round1130hTests::round1130i);
        groups.put("review_fixes", ReviewFixesTests::reviewFixes);
        groups.put("review_fixes_2", ReviewFixesTests::reviewFixes2);
        groups.put("review_fixes_3", ReviewFixes3Tests::reviewFixes3);
        groups.put("review_fixes_4", ReviewFixes3Tests::reviewFixes4);
        groups.put("studio_requests_dec2", ReviewFixes3Tests::studioRequestsDec2);
        groups.put("rv7", Rv7Tests::rv7);
        groups.put("rv8", Rv7Tests::rv8);
        groups.put("rv9", Rv7Tests::rv9);
        groups.put("rv10", Rv10Tests::rv10);
        groups.put("rv11", Rv10Tests::rv11);
        groups.put("rv12", Rv10Tests::rv12);
        groups.put("rv15", Rv15Tests::rv15);
        groups.put("rv17", Rv15Tests::rv17);
        groups.put("rv18", Rv15Tests::rv18);
        groups.put("rv19", Rv15Tests::rv19);
        groups.put("rv21", Rv21Tests::rv21);
        groups.put("rv22", Rv21Tests::rv22);
        groups.put("rv24", Rv21Tests::rv24);
        groups.put("rv25", Rv25Tests::rv25);
        groups.put("rv26", Rv25Tests::rv26);
        groups.put("rv27", Rv25Tests::rv27);
        groups.put("rv28", Rv28Tests::rv28);
        groups.put("rv29", Rv28Tests::rv29);
        groups.put("rv30", Rv28Tests::rv30);
        groups.put("rv31", Rv28Tests::rv31);
        groups.put("rv32", Rv32Tests::rv32);
        groups.put("rv44", Rv32Tests::rv44);
        groups.put("rv47", Rv47Tests::rv47);
        groups.put("rv48", Rv48Tests::rv48);
        groups.put("rv49", Rv49Tests::rv49);
        groups.put("rv50", Rv50Tests::rv50);
        groups.put("rv50_start", Rv50StartTests::rv50Start);
        groups.put("rv51", Rv49Tests::rv51);
        groups.put("rv_more", RvMoreTests::rvMore);
        groups.put("rv_previews", RvPageTests::rvPreviews);
        groups.put("rv_intro", RvPageTests::rvIntro);
    }
}
