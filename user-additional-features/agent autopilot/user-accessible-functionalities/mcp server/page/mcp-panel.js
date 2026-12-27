// Auto-pilot: MCP server (2026-12-24, the owner): its panel in Site Settings → Auto-pilot → MCP server. The agent autopilot
// add-on's side-panel.js shows it there (ADDONS["autopilot-mcp-server"].settingsPanel); without this folder that section
// says the add-on isn't installed. Talks to /api/autopilot-mcp (server/web/McpSettingsRoutes.java). Names start with mcp.
(() => {
  const MCP = { st: null, err: "" };
  const mcpCall = (method, path = "", body) => fetch("/api/autopilot-mcp" + path, { method, headers: body ? { "Content-Type": "application/json" } : {}, body: body ? JSON.stringify(body) : undefined })
    .then(async (r) => { const d = await r.json().catch(() => ({})); if (!r.ok) throw new Error(d.error || `failed (${r.status})`); return d; });
  const mcpLoad = () => mcpCall("GET").then((d) => { MCP.st = d; MCP.err = ""; }).catch((e) => { MCP.err = e.message; });
  const mcpBox = () => document.querySelector('[data-ss-panel="ap-mcp"]');
  function mcpRedraw() { const box = mcpBox(); if (box) { box.innerHTML = mcpRender(); mcpWire(box); } }
  async function mcpSave(body, path = "") {
    try { MCP.st = await mcpCall("POST", path, body || {}); MCP.err = ""; } catch (e) { MCP.err = e.message; toast(e.message); }
    mcpRedraw();
  }
  const mcpAddress = (s) => `http://127.0.0.1:${s.port}/mcp`;
  const PERM = { allowed: "Allowed", ask: "Ask me", never: "Never" };

  function mcpStatus(st) {
    const s = st.settings, run = st.status || {};
    if (!s.on) return `<span class="muted">Off. Nothing listens until you turn it on.</span>`;
    if (run.running) return `<b>Listening at ${esc(mcpAddress(s))}</b> <span class="muted">(this computer only${st.sessions ? `, ${st.sessions} assistant session${st.sessions === 1 ? "" : "s"} open` : ""})</span>`;
    return `<span class="mcp-problem">${esc(run.problem || "Not listening yet.")}</span>`;
  }

  function mcpGroupRow(g) {
    const why = !g.installed ? "Not installed" : g.permission !== "allowed" ? `${PERM[g.permission] || g.permission} in Permissions, so not offered` : g.chosen ? `${g.tools} tool${g.tools === 1 ? "" : "s"}` : "Off";
    return `<label class="ap-kv mcp-group"><span class="grow"><input type="checkbox" role="switch" data-mcp-group="${esc(g.id)}" ${g.chosen ? "checked" : ""} ${g.installed ? "" : "disabled"}> ${esc(g.name)} ${help(g.what)}</span><span class="muted">${esc(why)}</span></label>`;
  }

  function mcpRender() {
    const st = MCP.st;
    if (!st) return `<div class="muted">${MCP.err ? esc(MCP.err) : "Not loaded yet."}</div>`;
    const s = st.settings, over = st.groups.filter((g) => g.over_mcp), later = st.groups.filter((g) => !g.over_mcp);
    const desktop = JSON.stringify({ mcpServers: { "pixel-studios": st.bridge.endsWith(".bat")   // Windows runs a .bat through its command prompt
      ? { command: "cmd", args: ["/c", st.bridge, "--port", String(s.port)] } : { command: st.bridge, args: ["--port", String(s.port)] } } }, null, 2);
    const code = `claude mcp add --transport http pixel-studios ${mcpAddress(s)}`;
    return `<div class="muted" style="font-size:var(--size-small);margin-bottom:8px">Lets AI assistants on this computer (Claude Code, Claude Desktop and other MCP clients) use the studio with Auto-pilot's own tools. They get only the groups turned on here, and of those only the tools Permissions has at Allowed: an assistant can't show you an Ask me card. It never uses Auto-pilot's models.</div>
      <label class="ap-switch"><input type="checkbox" role="switch" id="mcp-on" ${s.on ? "checked" : ""}> Let AI assistants on this computer use the studio ${help("Turns the MCP server on. It listens on this computer only (127.0.0.1), so other computers and web pages can't reach it. It stays on when the studio starts again, until you turn it off.")}</label>
      <div class="ap-kv" style="margin-top:8px"><span>Port ${help("Where it listens. The studio itself is on its own port; pick another if this one is taken.")}</span><input type="number" id="mcp-port" min="1024" max="65535" value="${esc(String(s.port))}" style="width:90px" aria-label="Port"></div>
      <div class="mcp-status" style="font-size:var(--size-small);margin:6px 0">${mcpStatus(st)}</div>
      ${st.paused ? `<div class="mcp-problem" style="font-size:var(--size-small)">Auto-pilot is paused (General), so every tool call waits until you turn it back on.</div>` : ""}
      <div class="side-title">What assistants may use ${help("Reading the studio and the guides, and making and changing videos. Each group follows its setting in Permissions: Allowed tools are offered, Ask me and Never ones are not.")}</div>
      ${over.map(mcpGroupRow).join("")}
      <div class="muted" style="font-size:var(--size-small);margin-top:4px">Not over MCP yet: ${esc(later.map((g) => g.name).join(", "))}. Auto-pilot's own chats still do these.</div>
      <div class="side-title">Add it to an assistant ${help("Claude Code connects to the address. Claude Desktop starts a small program that passes its messages on; paste this into its claude_desktop_config.json. Either way the studio must be running with this switch on.")}</div>
      <div class="ap-kv"><span>Claude Code</span><button type="button" class="ghost" data-mcp-copy="code">Copy command</button></div>
      <pre class="mcp-code">${esc(code)}</pre>
      <div class="ap-kv"><span>Claude Desktop</span><button type="button" class="ghost" data-mcp-copy="desktop">Copy settings</button></div>
      <pre class="mcp-code">${esc(desktop)}</pre>
      <div class="side-title row between"><span>Recent calls ${help("The last calls assistants made: which tool, whether it worked, how long it took. Their arguments aren't kept.")}</span><span><button type="button" class="ghost" id="mcp-refresh">Refresh</button> <button type="button" class="ghost" id="mcp-clear" ${st.calls.length ? "" : "disabled"}>Clear</button></span></div>
      ${st.calls.length ? `<div class="mcp-calls">${st.calls.map((c) => `<div class="ap-kv"><span>${esc(String(c.at || "").replace("T", " ").slice(0, 19))}</span><span class="grow ${c.ok ? "" : "mcp-problem"}">${esc(c.tool)}${c.note ? ` · ${esc(c.note)}` : ""}</span><span class="muted">${c.ms ? esc(`${(c.ms / 1000).toFixed(1)} s`) : ""}</span></div>`).join("")}</div>` : `<div class="muted" style="font-size:var(--size-small)">No calls yet.</div>`}`;
  }

  function mcpWire(box) {
    if (!MCP.st) return;
    $("#mcp-on", box).onchange = (e) => mcpSave({ on: e.target.checked });
    $("#mcp-port", box).onchange = (e) => mcpSave({ port: +e.target.value || 0 });
    $$("[data-mcp-group]", box).forEach((c) => c.onchange = () => mcpSave({ groups: $$("[data-mcp-group]", box).filter((x) => x.checked).map((x) => x.dataset.mcpGroup) }));
    $$("[data-mcp-copy]", box).forEach((b) => b.onclick = () => copyText(b.parentElement.nextElementSibling.textContent, b));
    $("#mcp-refresh", box).onclick = () => mcpLoad().then(mcpRedraw);
    $("#mcp-clear", box).onclick = () => mcpSave(null, "/log/clear");
    if (typeof a11y === "function") a11y(box);
  }

  ADDONS["autopilot-mcp-server"] = { settingsPanel: { load: mcpLoad, render: mcpRender, wire: mcpWire } };
})();
