"""Test groups: instructions, guides."""
from pathlib import Path

from helpers.base import call, ok, state


def t_instructions(ctx):
    """Concepts → User's instructions: cards the owner turns on and off; the ones that are on are in one Markdown file."""
    for bad in ({"title": "", "text": "x"}, {"title": "x", "text": ""}, {"title": "x", "text": "y", "group": "x" * 41}, {"title": "x" * 101, "text": "y"}):
        assert call("POST", "/api/instructions", bad)[0] == 400, bad
    a = ok("/api/instructions", {"title": "Hinglish narration", "text": "Write narration in Hinglish.", "group": "Language & voice"})
    b = ok("/api/instructions", {"title": "No paid APIs", "text": "Use free tools only.", "group": "Tools & models", "enabled": False, "by": "Claude"})
    assert a["enabled"] is True and a["id"].startswith("ui-") and b["enabled"] is False and b["by"] == "Claude"
    md = (ctx["data"] / "work" / "user-instructions.md").read_text()
    assert "Hinglish narration" in md and "No paid APIs" not in md and "## Language & voice" in md, md
    ok(f"/api/instructions/{b['id']}", {"enabled": True})
    g = ok("/api/instructions", method="GET")
    assert "No paid APIs" in g["enabled_text"] and g["file"] == "work/user-instructions.md" and len(g["instructions"]) == 2
    assert [x["group"] for x in state()["instructions"]] == ["Language & voice", "Tools & models"]   # by topic
    ok(f"/api/instructions/{a['id']}", {"enabled": False})
    assert "Hinglish narration" not in (ctx["data"] / "work" / "user-instructions.md").read_text()
    assert call("POST", "/api/instructions/ui-nope", {"enabled": True})[0] == 404
    # topics of your own (folders for cards): added, used, renamed (cards follow), removed (cards move to Other)
    assert call("POST", "/api/instructions/topics", {"name": ""})[0] == 400 and call("POST", "/api/instructions/topics", {"name": "Other"})[0] == 400
    ok("/api/instructions/topics", {"name": "Mythology"})
    assert state()["instruction_topics"][-1] == "Mythology"
    ok(f"/api/instructions/{a['id']}", {"group": "Mythology", "enabled": True})
    ok("/api/instructions/topics/rename", {"from": "Mythology", "to": "Myths"})
    assert next(x for x in state()["instructions"] if x["id"] == a["id"])["group"] == "Myths" and "## Myths" in (ctx["data"] / "work" / "user-instructions.md").read_text()
    assert call("POST", "/api/instructions/topics/rename", {"from": "Other", "to": "X"})[0] == 400   # built-in topics stay
    ok("/api/instructions/topics/remove", {"name": "Myths"})
    assert next(x for x in state()["instructions"] if x["id"] == a["id"])["group"] == "Other" and "Myths" not in state()["instruction_topics"]
    ok(f"/api/instructions/{a['id']}", {"enabled": False})
    for x in (a, b):
        ok(f"/api/instructions/{x['id']}", method="DELETE")
    assert "(None are on right now.)" in (ctx["data"] / "work" / "user-instructions.md").read_text() and not state()["instructions"]
    # project folders inside folders: a folder is written Parent/Child; its parents are kept too
    p = ok("/api/projects", {"name": "Nested", "topic": "t", "site": "kling"})
    lay = {"folders": ["Space/Rockets"], "items": [{"id": p["id"], "folder": "Space/Rockets"}]}
    d = ok("/api/projects/layout", lay)
    assert "Space" in d["folders"] and "Space/Rockets" in d["folders"] and next(x for x in state()["projects"] if x["id"] == p["id"])["folder"] == "Space/Rockets", d
    for bad in (["Space//Rockets"], ["x" * 61 + "/a"], ["/Space"]):
        assert call("POST", "/api/projects/layout", {"folders": bad, "items": []})[0] == 400, bad
    ok("/api/projects/layout", {"folders": [], "items": [{"id": p["id"], "folder": ""}]})
    ok(f"/api/projects/{p['id']}", method="DELETE")


def t_guides(ctx):
    """2026-12-01: User's instructions → Guides: how-to knowledge for every project (title, topic, when to read it, the
    text). Listed with "read it when" in user-instructions.md; full texts in guides.md; deleted ones go to the bin."""
    g = ok("/api/guides", {"title": "TEST guide joints", "group": "Characters & rigs", "when": "drawing a character whose arms bend", "text": "1. Joints.\n2. Pivots."})
    assert g["id"].startswith("gd-") and g["when"] == "drawing a character whose arms bend", g
    assert any(x["id"] == g["id"] for x in state()["guides"]) and "Characters & rigs" in state()["guide_topics"]
    for bad in ({"title": "", "text": "x"}, {"title": "x", "text": ""}, {"title": "x", "text": "y", "when": "z" * 301}):
        assert call("POST", "/api/guides", bad)[0] == 400, bad
    work = next(p for p in Path(ctx["data"]).rglob("guides.md") if "versions" not in p.parts).parent
    assert "TEST guide joints" in (work / "guides.md").read_text() and "2. Pivots." in (work / "guides.md").read_text()
    ui = (work / "user-instructions.md").read_text()
    assert "## Guides" in ui and f"**TEST guide joints** ({g['id']}): read it when drawing a character whose arms bend" in ui and "2. Pivots." not in ui, ui[-400:]
    ok(f"/api/guides/{g['id']}", {"when": "bending arms"})
    assert "read it when bending arms" in (work / "user-instructions.md").read_text()
    ok(f"/api/guides/{g['id']}", method="DELETE")
    assert not any(x["id"] == g["id"] for x in state()["guides"]) and "TEST guide joints" not in (work / "guides.md").read_text()
