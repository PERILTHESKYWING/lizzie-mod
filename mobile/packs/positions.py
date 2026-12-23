"""Positions from professional games -> choose.json and count.json

Source: a folder of SGF files, e.g. Andries Brouwer's collection, homepages.cwi.nl/~aeb/go/games/.
Steps, in order: collect, glance, choose, count, build.
"""

import collections
import glob
import json
import os
import random

from common import KataGo, Notes, arguments, from_gtp, log_odds, parse_sgf, point, to_gtp, write_pack

YEARS = ("2024", "2025", "2026")
RANKS = ("12k", "5k", "1d", "3d", "5d", "7d", "9d")


def collect(args):
    """Two positions of every even, complete 19x19 game: an early and a late one."""
    random.seed(20261223)
    paths = sorted(glob.glob(os.path.join(args.source, "**", "*.sgf"), recursive=True))
    random.shuffle(paths)
    found = []
    for path in paths:
        text = open(path, encoding="utf-8", errors="ignore").read()
        if "(" not in text or "HA[" in text or "AB[" in text or not any(f"DT[{y}" in text for y in YEARS):
            continue
        node = root = parse_sgf(text)[0]
        info, moves = root["p"], []
        while node["k"]:
            node = node["k"][0]
            for colour, key in ((1, "B"), (2, "W")):
                if key in node["p"]:
                    moves.append((colour, point(node["p"][key][0])))
        komi = info.get("KM", ["6.5"])[0]
        if (info.get("SZ", ["19"])[0] != "19" or komi not in ("5.5", "6.5", "7.5") or len(moves) < 130
                or any(c != 1 + i % 2 for i, (c, _) in enumerate(moves)) or any(p < 0 for _, p in moves)):
            continue
        name = lambda key: info.get(key, [""])[0]
        for n in sorted({random.randint(16, 80), random.randint(81, min(170, len(moves) - 20))}):
            found.append({
                "moves": [p for _, p in moves[:n]], "komi": float(komi),
                "game": f"{name('PB')} – {name('PW')}, {name('DT')[:4]}",
            })
        if len(found) >= (args.limit or 1900):
            break
    json.dump(found, open(os.path.join(args.work, "positions.json"), "w"), ensure_ascii=False)
    print(len(found), "positions")


def query(position, extra=()):
    moves = [*position["moves"], *extra]
    return {
        "moves": [["BW"[i % 2], to_gtp(p)] for i, p in enumerate(moves)], "komi": position["komi"],
        "rules": "chinese" if position["komi"] == 7.5 else "japanese",
    }


def glance(args, positions):
    """What each rank would play, and what KataGo's own network makes of the position, from one look each."""
    notes = Notes(args, "glance.json")
    queries = [{
        "id": f"{i}:{rank}", "maxVisits": 1, "includePolicy": True, **query(p),
        "overrideSettings": {"humanSLProfile": f"rank_{rank}", "ignorePreRootHistory": False},
    } for i, p in enumerate(positions) for rank in RANKS if rank not in notes.data.get(str(i), {}).get("human", {})]

    def answered(name, answer):
        i, rank = name.split(":")
        d = notes.data.setdefault(i, {"human": {}})
        d["human"][rank] = {str(p): round(v, 3) for p, v in enumerate(answer["humanPolicy"][:361]) if v >= 0.015}
        if rank == "9d":
            d["policy"] = {str(p): round(v, 3) for p, v in enumerate(answer["policy"][:361]) if v >= 0.02}
            d["lead"], d["win"] = answer["rootInfo"]["scoreLead"], answer["rootInfo"]["winrate"]

    engine = KataGo(args, human=True)
    engine.ask(queries, answered, notes, every=1400)
    engine.close()
    notes.save()


def tempting(d):
    """How much people of all ranks like moves here that KataGo does not."""
    top = 0
    for rank, moves in d["human"].items():
        if moves:
            p = max(moves, key=moves.get)
            if d["policy"].get(p, 0) < 0.12:
                top += moves[p] * (1.5 if rank in ("5d", "7d", "9d") else 1)
    return top


def choose(args, positions):
    """Searches the positions where people go wrong, and then every popular move the search passed over."""
    random.seed(5)
    seen, notes = Notes(args, "glance.json").data, Notes(args, "choose.json")
    open_games = [i for i, d in seen.items() if abs(d["lead"]) <= 14 and 0.07 < d["win"] < 0.93 and d["policy"]]
    open_games.sort(key=lambda i: -tempting(seen[i]) * random.uniform(0.7, 1.3))
    rest = open_games[170:]
    random.shuffle(rest)
    picked = open_games[:170] + rest[:50]
    random.shuffle(picked)
    todo = [i for i in picked[:args.limit or None] if i not in notes.data]
    engine = KataGo(args)
    for start in range(0, len(todo), 16):
        part = todo[start:start + 16]
        roots = engine.ask([{
            "id": i, "maxVisits": 100, "analysisPVLen": 9, "overrideSettings": {"wideRootNoise": 0.04},
            **query(positions[int(i)]),
        } for i in part])
        queries = []
        for i in part:
            have = {from_gtp(m["move"]) for m in roots[i]["moveInfos"] if m["visits"] >= 16}
            want = []
            for rank, moves in seen[i]["human"].items():
                for p, share in moves.items():
                    if share >= (0.2 if rank == "12k" else 0.13) and int(p) not in have and int(p) not in want:
                        want.append(int(p))
            queries += [{"id": f"{i}:{p}", "maxVisits": 32, "analysisPVLen": 8, **query(positions[int(i)], [p])}
                        for p in want[:5]]
        after = engine.ask(queries)
        for i in part:
            sign = 1 if len(positions[int(i)]["moves"]) % 2 == 0 else -1
            moves = [[from_gtp(m["move"]), sign * m["scoreLead"], m["visits"], [from_gtp(x) for x in m["pv"][1:9]]]
                     for m in roots[i]["moveInfos"] if m["visits"] >= 16]
            for name, answer in after.items():
                j, p = name.split(":")
                if j == i:
                    line = answer["moveInfos"][0]["pv"][:8] if answer["moveInfos"] else []
                    moves.append([int(p), sign * answer["rootInfo"]["scoreLead"], answer["rootInfo"]["visits"],
                                  [from_gtp(x) for x in line]])
            notes.data[i] = moves
        notes.save()
        print(len(notes.data), "searched", flush=True)
    engine.close()


def count(args, positions):
    """Who is ahead and who owns what, for 320 later positions with leads spread from 0 to 24 points."""
    random.seed(9)
    seen, notes = Notes(args, "glance.json").data, Notes(args, "count.json")
    late = [i for i, d in seen.items() if abs(d["lead"]) <= 24 and len(positions[int(i)]["moves"]) >= 70]
    random.shuffle(late)
    by_lead = collections.defaultdict(list)
    for i in late:
        by_lead[abs(seen[i]["lead"]) // 3].append(i)
    picked = []
    while len(picked) < (args.limit or 320) and any(by_lead.values()):
        picked += [by_lead[k].pop() for k in sorted(by_lead) if by_lead[k]]
    engine = KataGo(args)
    engine.ask([{"id": i, "maxVisits": 40, "includeOwnership": True, **query(positions[int(i)])}
                for i in picked[:args.limit or 320] if i not in notes.data],
               lambda i, a: notes.data.__setitem__(i, {
                   "v": round(a["rootInfo"]["scoreLead"], 1), "o": [round(9 * v) for v in a["ownership"]]}),
               notes, every=20)
    engine.close()
    notes.save()


def build(args, positions):
    seen, left_out, items = Notes(args, "glance.json").data, collections.Counter(), []
    for i, moves in Notes(args, "choose.json").data.items():
        human = {rank: {int(p): v for p, v in m.items()} for rank, m in seen[i]["human"].items()}
        best = {}
        for p, lead, visits, line in moves:
            if p >= 0 and (p not in best or visits > best[p][1]):
                best[p] = (lead, visits, line)
        searched = [lead for lead, visits, _ in best.values() if visits >= 30] or [m[0] for m in best.values()]
        listed = sorted(([p, round(max(0, max(searched) - lead), 1),
                          round(max(human[r].get(p, 0) for r in ("5k", "1d", "5d", "9d")), 2), line]
                         for p, (lead, _, line) in best.items()), key=lambda c: (c[1], -c[2]))
        good = [c[0] for c in listed if c[1] <= 1]
        share = {r: sum(human[r].get(p, 0) for p in good) for r in RANKS}
        reason = (
            "too few moves" if len(best) < 2 else
            "anything goes" if len(good) > 4 else
            "nothing tempting" if not any(
                c[1] >= 1.5 and max(human[r].get(c[0], 0) for r in RANKS) >= 0.12 for c in listed) else
            "a popular move was never searched"
            if any(v >= 0.22 and p not in best for m in human.values() for p, v in m.items()) else
            "stronger players find it less" if share["9d"] < share["12k"] - 0.05 else None)
        if reason:
            left_out[reason] += 1
            continue
        items.append({
            "id": f"c{i}", "r": sum(log_odds(v) for v in share.values()) / len(share),
            "s": {r: round(v, 2) for r, v in share.items()}, "m": positions[int(i)]["moves"],
            "k": positions[int(i)]["komi"], "g": positions[int(i)]["game"],
            "c": [c for n, c in enumerate(listed) if n == 0 or c[1] <= 1 or c[2] >= 0.05][:7],
        })
    # the order in which all ranks together find the good moves, spread from 14 kyu to 9 dan
    for n, item in enumerate(sorted(items, key=lambda item: -item["r"])):
        item["r"] = round(600 + 2400 * n / max(1, len(items) - 1))
    print("left out:", dict(left_out))
    write_pack(args, "choose.json", items)
    write_pack(args, "count.json", [{
        "id": f"n{i}", "m": positions[int(i)]["moves"], "k": positions[int(i)]["komi"], **d,
        "g": positions[int(i)]["game"],
    } for i, d in Notes(args, "count.json").data.items()])


if __name__ == "__main__":
    options = arguments(__doc__)
    if options.step == "collect":
        collect(options)
    else:
        every = json.load(open(os.path.join(options.work, "positions.json")))
        {"glance": glance, "choose": choose, "count": count, "build": build}[options.step](options, every)
