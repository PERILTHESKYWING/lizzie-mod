"""Life-and-death problems -> read.json

Source: github.com/gogameguru/go-problems, folder weekly-go-problems (easy, intermediate, hard).
Steps, in order: parse, rate, own, build.
"""

import collections
import glob
import json
import os

from common import KataGo, Notes, arguments, clean, log_odds, parse_sgf, point, to_gtp, write_pack

LEVELS = ("easy", "intermediate", "hard")
RANKS = ["18k", "12k", "7k", "3k", "1d", "3d", "5d", "7d", "9d"]


def parse(args):
    """Trees with every branch marked right or wrong; a node is {m: point, c: colour, ok, k: next, t: text}."""
    problems = []
    for level in LEVELS:
        for path in sorted(glob.glob(os.path.join(args.source, level, "*.sgf"))):
            root = parse_sgf(open(path, encoding="utf-8", errors="replace").read())[0]
            setup = root["p"].get("AB", []) + root["p"].get("AW", [])
            nodes = [n for n in root["k"] if "B" in n["p"] or "W" in n["p"]]
            kids = [branch(n) for n in nodes]
            colours = {k["c"] for k in kids}
            if (any(":" in v for v in setup) or root["p"].get("SZ", ["19"])[0] != "19"
                    or len(nodes) != len(root["k"]) or len(colours) != 1 or not any(k["ok"] for k in kids)):
                print("left out:", path)
                continue
            problems.append({
                "level": level, "first": colours.pop(), "k": kids,
                "b": [point(v) for v in root["p"].get("AB", [])],
                "w": [point(v) for v in root["p"].get("AW", [])],
            })
    json.dump(problems, open(os.path.join(args.work, "problems.json"), "w"))
    print(len(problems), "problems")


def branch(node):
    move = node["p"].get("B") or node["p"].get("W")
    text = clean(node["p"].get("C", [""])[0])
    kids = [branch(k) for k in node["k"] if "B" in k["p"] or "W" in k["p"]]
    out = {
        "m": point(move[0]), "c": 1 if "B" in node["p"] else 2, "k": kids,
        "ok": "correct" in text.lower() or any(k["ok"] for k in kids),
    }
    if text and text.lower().rstrip(".") != "correct":
        out["t"] = text
    return out


def setup(problem):
    return [["B", to_gtp(p)] for p in problem["b"]] + [["W", to_gtp(p)] for p in problem["w"]]


def rate(args, problems):
    """How much of each rank's attention goes to a right move, at every step of the answer (one look each)."""
    notes, queries, right = Notes(args, "rate.json"), [], {}
    for i, problem in enumerate(problems):
        me, nodes, moves, step = problem["first"], problem["k"], [], 0
        while nodes:
            following = next((k for k in nodes if k["ok"]), None)
            if nodes[0]["c"] == me:
                for rank in RANKS:
                    name = f"{i}:{step}:{rank}"
                    right[name] = [k["m"] for k in nodes if k["ok"]]
                    if name not in notes.data:
                        queries.append({
                            "id": name, "initialStones": setup(problem), "initialPlayer": "BW"[me - 1],
                            "moves": moves[:], "rules": "chinese", "komi": 7.5, "maxVisits": 1,
                            "includePolicy": True, "overrideSettings": {"humanSLProfile": f"rank_{rank}"},
                        })
                step += 1
            else:
                following = following or nodes[0]
            if not following:
                break
            moves.append(["BW"[following["c"] - 1], to_gtp(following["m"])])
            nodes = following["k"]

    def answered(name, answer):
        problem = problems[int(name.split(":")[0])]
        stones = problem["b"] + problem["w"]
        xs, ys = [p % 19 for p in stones], [p // 19 for p in stones]
        near = [p for p in range(361)
                if min(xs) - 2 <= p % 19 <= max(xs) + 2 and min(ys) - 2 <= p // 19 <= max(ys) + 2]
        policy = {p: max(0, answer["humanPolicy"][p]) for p in near}
        whole = sum(policy.values()) or 1
        notes.data[name] = round(sum(policy.get(p, 0) for p in right[name]) / whole, 4)

    engine = KataGo(args, human=True)
    engine.ask(queries, answered, notes)
    engine.close()
    notes.save()


def own(args, problems):
    """Who owns each point after the right line, and after a wrong first move is answered."""
    def depth(node):
        return 1 + max((depth(k) for k in node["k"]), default=0)

    def line(problem, good):
        nodes, moves = problem["k"], []
        while nodes:
            options = [k for k in nodes if k["ok"] == good]
            if not options and good and nodes[0]["c"] == problem["first"]:
                break
            node = max(options or nodes, key=depth)
            moves.append(["BW"[node["c"] - 1], to_gtp(node["m"])])
            nodes = node["k"]
        return moves

    notes, queries = Notes(args, "own.json"), []
    for i, problem in enumerate(problems):
        for name, good in (("right", True), ("wrong", False)):
            moves = line(problem, good)
            if moves and f"{i}:{name}" not in notes.data:
                queries.append({
                    "id": f"{i}:{name}", "initialStones": setup(problem),
                    "initialPlayer": "BW"[problem["first"] - 1], "moves": moves, "rules": "chinese",
                    "komi": 7.5, "maxVisits": 2, "includeOwnership": True,
                })
    engine = KataGo(args)
    engine.ask(queries, lambda name, a: notes.data.__setitem__(name, [round(v, 2) for v in a["ownership"]]), notes)
    engine.close()
    notes.save()


def goal(problem, right, wrong):
    """
    What only the right line brings: the other side's stones end up dead (kill, or capture for a few of
    them and for races), or the first player's end up alive (live, or save for one or two).
    """
    if not right or not wrong:
        return None
    sign = 1 if problem["first"] == 1 else -1
    mine, theirs = (problem["b"], problem["w"]) if sign == 1 else (problem["w"], problem["b"])
    saved = len([p for p in mine if sign * right[p] > 0.5 and sign * wrong[p] < -0.2])
    taken = len([p for p in theirs if sign * right[p] > 0.5 and sign * wrong[p] < 0.2])
    if taken >= 3 and taken > saved:
        return "kill"
    if saved >= 3 and saved > taken:
        return "live"
    if taken:
        return "capture"
    return "save" if saved else None


def tree(nodes):
    """[point, right?, following nodes?, text?]"""
    out = []
    for k in sorted(nodes, key=lambda k: -k["ok"]):
        node = [k["m"], 1 if k["ok"] else 0, tree(k["k"])]
        if len(k.get("t", "")) in range(1, 90):
            node.append(k["t"])
        while len(node) > 2 and node[-1] == []:
            node.pop()
        out.append(node)
    return out


def build(args, problems):
    """
    Rating: the problems in the order in which nine ranks see the whole line at a glance, spread evenly
    from 17 kyu to 9 dan. The source's three levels come out as thirds that way.
    """
    shares, ownership = Notes(args, "rate.json").data, Notes(args, "own.json").data
    first, ease = {}, {}
    for i in range(len(problems)):
        whole, step = [1] * 9, 0
        while all(f"{i}:{step}:{r}" in shares for r in RANKS):
            seen = [shares[f"{i}:{step}:{r}"] for r in RANKS]
            first.setdefault(i, seen)
            whole = [a * max(0.004, b) for a, b in zip(whole, seen)]
            step += 1
        ease[i] = sum(log_odds(p, 1e-9, 0.995) for p in whole) / 9
    order = {i: n for n, i in enumerate(sorted(ease, key=lambda i: -ease[i]))}
    items, goals = [], collections.Counter()
    for i, problem in enumerate(problems):
        what = goal(problem, ownership.get(f"{i}:right"), ownership.get(f"{i}:wrong"))
        goals[what] += 1
        items.append({
            "id": f"g{i}", "r": round(300 + 2650 * order[i] / (len(problems) - 1)),
            "s": {r: round(v, 2) for r, v in zip(RANKS, first[i])},
            "b": problem["b"], "w": problem["w"], "t": tree(problem["k"]), **({"goal": what} if what else {}),
        })
    print(dict(goals))
    write_pack(args, "read.json", items)


if __name__ == "__main__":
    options = arguments(__doc__)
    if options.step == "parse":
        parse(options)
    else:
        every = json.load(open(os.path.join(options.work, "problems.json")))
        {"rate": rate, "own": own, "build": build}[options.step](options, every[:options.limit or None])
