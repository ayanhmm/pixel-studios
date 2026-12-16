"""Pixel Studios → Explainer blocks → Manim clips (2026-12-13): makes one short clip with Manim Community Edition
(MIT) from a recipe and its numbers. Only recipes written here run: a clip's text is never run as code (an expression is
read by a small parser of its own, LaTeX only with known commands).

  python pixel_manim.py --status              {"manim": true|false, "version": "...", "latex": true|false}
  python pixel_manim.py --check SPEC.json     {"ok": true} or {"error": "..."} (no Manim needed)
  python pixel_manim.py SPEC.json OUT_DIR     makes OUT_DIR/clip.mp4 and prints {"file": "..."}

SPEC is {"recipe": "equation" | "graph" | "shapes" | "number_line", "params": {...}, "shape": "wide" | "square" | "tall"}.
Clips are light on purpose (720p, 30 fps, a few seconds) for an 8 GB Mac.
"""
import ast
import json
import math
import os
import re
import shutil
import sys

SHAPES = {"wide": (1280, 720), "square": (720, 720), "tall": (720, 1280)}
SHAPE_NAMES = ["circle", "square", "triangle", "star", "hexagon"]

# ------------------------------------------------------------------ checking a spec
LATEX_COMMANDS = set("""frac dfrac tfrac sqrt cdot times div pm mp le leq ge geq neq ne approx equiv sim propto to rightarrow
leftarrow Rightarrow Leftrightarrow implies iff infty sum prod int iint oint lim partial nabla left right big Big quad qquad
sin cos tan cot sec csc arcsin arccos arctan sinh cosh tanh log ln exp min max det
alpha beta gamma delta epsilon varepsilon zeta eta theta vartheta iota kappa lambda mu nu xi pi varpi rho sigma tau upsilon
phi varphi chi psi omega Gamma Delta Theta Lambda Xi Pi Sigma Phi Psi Omega
mathrm mathbf mathit mathbb mathcal text overline underline hat bar vec dot ddot tilde prime circ degree
in notin subset subseteq cup cap forall exists neg land lor angle triangle perp parallel cdots ldots dots vdots
binom pmatrix bmatrix matrix begin end""".split())
LATEX_ENVIRONMENTS = {"pmatrix", "bmatrix", "matrix"}
LATEX_OK_CHARS = re.compile(r"[A-Za-z0-9 \t+\-=*/^_{}()\[\],.|<>!':;\\]*")


def latex_error(line):
    if not isinstance(line, str) or not line.strip():
        return "a line is LaTeX text"
    if len(line) > 200:
        return "a line is up to 200 characters"
    if not LATEX_OK_CHARS.fullmatch(line):
        return "a line has a character LaTeX lines can't have here (% # $ & ~ \" @ and the like)"
    for name in re.findall(r"\\([A-Za-z]+)", line):
        if name not in LATEX_COMMANDS:
            return "\\%s isn't one of the LaTeX commands clips can use" % name
    for env in re.findall(r"\\(?:begin|end)\s*\{([^}]*)\}", line):
        if env not in LATEX_ENVIRONMENTS:
            return "only the pmatrix, bmatrix and matrix environments can be used"
    if re.search(r"\\(?:begin|end)(?!\s*\{)", line):
        return "\\begin and \\end take an environment's name"
    if line.count("{") != line.count("}"):
        return "a line's { and } don't pair up"
    return None


FUNCS = {"sin": math.sin, "cos": math.cos, "tan": math.tan, "exp": math.exp, "log": math.log, "sqrt": math.sqrt, "abs": abs}
NAMES = {"pi": math.pi, "e": math.e}


def parse_expression(text):
    """y = f(x), from numbers, x, pi, e, + - * / ** and the functions above only. Returns a function of x."""
    if not isinstance(text, str) or not text.strip() or len(text) > 120:
        raise ValueError("the expression is up to 120 characters")
    tree = ast.parse(text.strip().replace("^", "**"), mode="eval")

    def check(n):
        if isinstance(n, ast.Expression):
            return check(n.body)
        if isinstance(n, ast.BinOp) and isinstance(n.op, (ast.Add, ast.Sub, ast.Mult, ast.Div, ast.Pow)):
            check(n.left), check(n.right)
            if isinstance(n.op, ast.Pow) and not (isinstance(n.right, ast.Constant) or (isinstance(n.right, ast.UnaryOp) and isinstance(n.right.operand, ast.Constant))):
                raise ValueError("a power is a number (x**2), not an expression")
            return
        if isinstance(n, ast.UnaryOp) and isinstance(n.op, (ast.USub, ast.UAdd)):
            return check(n.operand)
        if isinstance(n, ast.Constant) and isinstance(n.value, (int, float)) and not isinstance(n.value, bool):
            if abs(n.value) > 1e6:
                raise ValueError("numbers are up to a million")
            return
        if isinstance(n, ast.Name) and (n.id == "x" or n.id in NAMES):
            return
        if isinstance(n, ast.Call) and isinstance(n.func, ast.Name) and n.func.id in FUNCS and len(n.args) == 1 and not n.keywords:
            return check(n.args[0])
        raise ValueError("the expression can use x, numbers, pi, e, + - * / ** and %s" % ", ".join(sorted(FUNCS)))

    check(tree)

    def ev(n, x):
        if isinstance(n, ast.Expression):
            return ev(n.body, x)
        if isinstance(n, ast.BinOp):
            a, b = ev(n.left, x), ev(n.right, x)
            if isinstance(n.op, ast.Add):
                return a + b
            if isinstance(n.op, ast.Sub):
                return a - b
            if isinstance(n.op, ast.Mult):
                return a * b
            if isinstance(n.op, ast.Div):
                return a / b
            if abs(b) > 10:
                raise ValueError("a power is up to 10")
            return a ** b
        if isinstance(n, ast.UnaryOp):
            v = ev(n.operand, x)
            return -v if isinstance(n.op, ast.USub) else v
        if isinstance(n, ast.Constant):
            return float(n.value)
        if isinstance(n, ast.Name):
            return x if n.id == "x" else NAMES[n.id]
        return FUNCS[n.func.id](ev(n.args[0], x))

    def f(x):
        try:
            v = ev(tree, float(x))
            return v if isinstance(v, (int, float)) and math.isfinite(v) else float("nan")
        except (ArithmeticError, ValueError, TypeError):
            return float("nan")

    return f


def number(p, key, lo, hi, default):
    v = p.get(key, default)
    if isinstance(v, bool) or not isinstance(v, (int, float)) or not math.isfinite(v) or v < lo or v > hi:
        raise ValueError("%s is a number from %s to %s" % (key, lo, hi))
    return float(v)


def check_spec(spec):
    """The spec made safe (or ValueError with words for the owner)."""
    if not isinstance(spec, dict):
        raise ValueError("a clip is {recipe, params, shape}")
    recipe, p, shape = spec.get("recipe"), spec.get("params") or {}, spec.get("shape") or "wide"
    if shape not in SHAPES:
        raise ValueError("shape is wide, square or tall")
    if not isinstance(p, dict):
        raise ValueError("params is {…}")
    if recipe == "equation":
        lines = p.get("lines")
        if not isinstance(lines, list) or not 1 <= len(lines) <= 4:
            raise ValueError("an equation is 1 to 4 lines")
        for line in lines:
            bad = latex_error(line)
            if bad:
                raise ValueError(bad)
        out = {"lines": [l.strip() for l in lines]}
    elif recipe == "graph":
        parse_expression(p.get("expression"))
        a, b = number(p, "x_min", -1000, 1000, -3), number(p, "x_max", -1000, 1000, 3)
        if b - a < 1e-6:
            raise ValueError("x to is bigger than x from")
        out = {"expression": p["expression"].strip(), "x_min": a, "x_max": b}
    elif recipe == "shapes":
        names = p.get("shapes")
        if not isinstance(names, list) or not 2 <= len(names) <= 5 or any(n not in SHAPE_NAMES for n in names):
            raise ValueError("shapes are 2 to 5 of " + ", ".join(SHAPE_NAMES))
        out = {"shapes": names}
    elif recipe == "number_line":
        a, b = number(p, "min", -10000, 10000, 0), number(p, "max", -10000, 10000, 10)
        if b <= a:
            raise ValueError("To is bigger than From")
        marks = p.get("marks") or []
        if not isinstance(marks, list) or len(marks) > 6 or any(isinstance(m, bool) or not isinstance(m, (int, float)) or not a <= m <= b for m in marks):
            raise ValueError("marks are up to 6 numbers on the line")
        out = {"min": a, "max": b, "marks": [float(m) for m in marks]}
    else:
        raise ValueError("recipe is equation, graph, shapes or number_line")
    return {"recipe": recipe, "params": out, "shape": shape}


# ------------------------------------------------------------------ making it
def latex_here():
    return shutil.which("latex") is not None and shutil.which("dvisvgm") is not None


def nice_step(span):
    raw = span / 8
    mag = 10 ** math.floor(math.log10(raw)) if raw > 0 else 1
    for k in (1, 2, 5, 10):
        if raw <= k * mag:
            return k * mag
    return 10 * mag


def label(v):
    return str(int(v)) if float(v).is_integer() else ("%.2f" % v).rstrip("0").rstrip(".")


def make(spec, out_dir):
    import manim as M  # (only here: --check and --status don't need it)

    w, h = SHAPES[spec["shape"]]
    p, recipe = spec["params"], spec["recipe"]
    os.makedirs(out_dir, exist_ok=True)
    cfg = {"pixel_width": w, "pixel_height": h, "frame_rate": 30, "frame_height": 8.0, "frame_width": 8.0 * w / h,
           "media_dir": out_dir, "output_file": "clip", "disable_caching": True, "background_color": "#000000",
           "verbosity": "ERROR", "progress_bar": "none", "write_to_movie": True}
    fit_w = 8.0 * w / h * 0.85

    class Clip(M.Scene):
        def construct(self):
            if recipe == "equation":
                parts = [M.MathTex(l) for l in p["lines"]]
                for m in parts:
                    if m.width > fit_w:
                        m.scale_to_fit_width(fit_w)
                self.play(M.Write(parts[0]), run_time=1.5)
                for a, b in zip(parts, parts[1:]):
                    self.wait(0.8)
                    self.play(M.TransformMatchingShapes(a, b), run_time=1.2)
            elif recipe == "graph":
                f, a, b = parse_expression(p["expression"]), p["x_min"], p["x_max"]
                ys = [f(a + (b - a) * i / 200) for i in range(201)]
                ys = [y for y in ys if math.isfinite(y)]
                lo, hi = (min(ys), max(ys)) if ys else (-1, 1)
                if hi - lo < 1e-6:
                    lo, hi = lo - 1, hi + 1
                pad = (hi - lo) * 0.1
                ax = M.Axes(x_range=[a, b, nice_step(b - a)], y_range=[lo - pad, hi + pad, nice_step(hi - lo)],
                            x_length=fit_w, y_length=8.0 * 0.75, tips=False)
                curve = ax.plot(lambda x: f(x), x_range=[a, b, (b - a) / 200], use_smoothing=False,
                                discontinuities=None, color=M.YELLOW)
                name = M.Text("y = " + p["expression"], font_size=30).to_corner(M.UL)
                self.play(M.Create(ax), run_time=1)
                self.play(M.Create(curve), M.FadeIn(name), run_time=2)
            elif recipe == "shapes":
                made = {"circle": lambda: M.Circle(), "square": lambda: M.Square(), "triangle": lambda: M.Triangle(),
                        "star": lambda: M.Star(), "hexagon": lambda: M.RegularPolygon(6)}
                colours = [M.BLUE, M.YELLOW, M.GREEN, M.RED, M.PURPLE]
                shapes = [made[n]().scale(1.6).set_fill(colours[i], opacity=0.6).set_stroke(colours[i], 4) for i, n in enumerate(p["shapes"])]
                self.play(M.Create(shapes[0]), run_time=1)
                for s in shapes[1:]:
                    self.wait(0.4)
                    self.play(M.Transform(shapes[0], s), run_time=1)
            else:
                a, b = p["min"], p["max"]
                step = nice_step(b - a)
                line = M.NumberLine(x_range=[a, b, step], length=fit_w, include_numbers=False)
                nums = M.VGroup(*[M.Text(label(a + i * step), font_size=24).next_to(line.n2p(a + i * step), M.DOWN)
                                  for i in range(int(round((b - a) / step)) + 1) if a + i * step <= b + 1e-9])
                self.play(M.Create(line), M.FadeIn(nums), run_time=1.2)
                for m in p["marks"]:
                    dot = M.Dot(line.n2p(m), color=M.YELLOW, radius=0.12)
                    tag = M.Text(label(m), font_size=30, color=M.YELLOW).next_to(dot, M.UP)
                    self.play(M.GrowFromCenter(dot), M.FadeIn(tag), run_time=0.6)
            self.wait(1)

    with M.tempconfig(cfg):
        scene = Clip()
        scene.render()
        made = str(scene.renderer.file_writer.movie_file_path)
    final = os.path.join(out_dir, "clip.mp4")
    shutil.move(made, final)
    return final


def main(argv):
    try:
        if len(argv) == 2 and argv[1] == "--status":
            try:
                import manim
                ok, version = True, getattr(manim, "__version__", "")
            except Exception as e:  # (any import problem: not ready)
                ok, version = False, ""
                print(json.dumps({"manim": False, "why": str(e)[:200], "latex": latex_here()}))
                return 0
            print(json.dumps({"manim": ok, "version": version, "latex": latex_here()}))
            return 0
        if len(argv) == 3 and argv[1] == "--check":
            with open(argv[2], encoding="utf-8") as f:
                check_spec(json.load(f))
            print(json.dumps({"ok": True}))
            return 0
        if len(argv) == 3:
            with open(argv[1], encoding="utf-8") as f:
                spec = check_spec(json.load(f))
            if spec["recipe"] == "equation" and not latex_here():
                raise ValueError("Equations need LaTeX (BasicTeX on a Mac): see the guide's Manim steps.")
            print(json.dumps({"file": make(spec, argv[2])}))
            return 0
        print(__doc__)
        return 2
    except ValueError as e:
        print(json.dumps({"error": str(e)}))
        return 3


if __name__ == "__main__":
    sys.exit(main(sys.argv))
