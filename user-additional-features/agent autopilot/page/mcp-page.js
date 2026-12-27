// Auto-pilot: the MCP server section (2026-12-24, owner): /autopilot/mcp, the third top tab beside Agent Chat and Agent Workflows.
// It explains what MCP is, shows whether the server is on, and links to its settings (Site Settings → Auto-pilot → MCP server).
// The server and its settings panel are the "Auto-pilot: MCP server" add-on (user-accessible-functionalities/mcp server); without it
// this page says so. Names start with mcp.
(() => {
  const mcpOn = () => view.page === "autopilot" && String(view.reelId || "").split("/")[0] === "mcp";
  const MP = { st: null, err: "" };
  function mcpGo() {
    if (location.pathname !== "/autopilot/mcp") history.pushState(null, "", "/autopilot/mcp");
    view = parseHash(); window.scrollTo(0, 0); render();
  }
  const mcpAddress = (s) => `http://127.0.0.1:${s.port}/mcp`;
  function mcpState(st) {
    if (!st) return `<span class="muted">${MP.err ? esc(MP.err) : "Checking…"}</span>`;
    const s = st.settings, run = st.status || {};
    if (!s.on) return `<span class="badge">Off</span> <span class="muted">Nothing listens until you turn it on in the settings.</span>`;
    if (run.running) return `<span class="badge ready">On</span> Listening at <b>${esc(mcpAddress(s))}</b> <span class="muted">(this computer only${st.sessions ? `, ${st.sessions} assistant session${st.sessions === 1 ? "" : "s"} open` : ""})</span>`;
    return `<span class="badge">On, not listening</span> <span class="muted">${esc(run.problem || "It is not listening yet.")}</span>`;
  }
  function mcpDraw() {
    if (!mcpOn()) return;
    const installed = !!ADDONS["autopilot-mcp-server"]?.settingsPanel, st = MP.st;
    const offered = st ? st.groups.filter((g) => g.over_mcp && g.installed && g.chosen && g.permission === "allowed") : [];
    const tools = offered.reduce((n, g) => n + (g.tools || 0), 0);
    $("#main").innerHTML = `${apSections("mcp")}
      <div class="card nofold" id="mcp-now"><h2>Right now</h2>
        ${installed ? `<div class="mcp-now-line">${mcpState(st)}</div>
          ${st && st.settings.on ? `<div class="muted" style="font-size:var(--size-note);margin-top:6px">${offered.length ? `Offering ${tools} tool${tools === 1 ? "" : "s"} in ${offered.length} group${offered.length === 1 ? "" : "s"}: ${esc(offered.map((g) => g.name).join(", "))}.` : "No group is offered at the moment."}</div>` : ""}
          <div class="row" style="gap:8px;margin-top:10px;flex-wrap:wrap"><button type="button" id="mcp-open-settings" data-tip="Site Settings → Auto-pilot → MCP server: the on switch, port, groups, the lines to add it to Claude, and recent calls">⚙ Open MCP server settings</button></div>`
        : `${missingAddOnHtml("Auto-pilot: MCP server")}<div class="muted" style="font-size:var(--size-small)">It would let AI assistants on this computer (Claude Code, Claude Desktop) use the studio with Auto-pilot's tools.</div>`}
      </div>
      <div class="card nofold" id="mcp-about"><h2>What is MCP?</h2>
        <p>MCP (the Model Context Protocol) is a common way for an AI assistant to use another program's tools. Think of a plug socket: any assistant that has the plug, such as Claude Code or Claude Desktop, can connect to anything that offers the socket.</p>
        <p>Here, the studio offers the socket. An assistant on this computer can read the studio and its guides, and make or change videos, using the same tools Auto-pilot uses in its own chats. The assistant on the other end is the model, so these calls use none of Auto-pilot's models and don't count toward its Caps.</p>
        <ul class="muted" style="font-size:var(--size-note);margin:6px 0 0 18px">
          <li><b>Off until you turn it on.</b> It listens on this computer only (127.0.0.1) and refuses anything from elsewhere.</li>
          <li><b>You choose what it may use.</b> Only tools set to Allowed in Permissions are offered, and you can turn off whole groups.</li>
          <li><b>Pausing Auto-pilot pauses it too.</b></li></ul></div>`;
    wireSections();
    $("#mcp-open-settings")?.addEventListener("click", () => apOpenSettings("mcp"));
    if (typeof a11y === "function") a11y($("#main"));
  }
  function mcpPage() {
    mcpDraw();
    if (!ADDONS["autopilot-mcp-server"]?.settingsPanel) return;
    fetch("/api/autopilot-mcp").then(async (r) => { const d = await r.json().catch(() => ({})); if (!r.ok) throw new Error(d.error || `failed (${r.status})`); return d; })
      .then((d) => { MP.st = d; MP.err = ""; }, (e) => { MP.err = e.message; }).then(mcpDraw);
  }
  Object.assign(window, { mcpOn, mcpGo, mcpPage });
})();
