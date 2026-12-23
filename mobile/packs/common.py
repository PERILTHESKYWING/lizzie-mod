"""Shared by the question makers: SGF reading, coordinates, and a thin client for KataGo's analysis engine."""

import argparse
import json
import math
import os
import re
import subprocess
import tempfile
import threading

COLUMNS = "ABCDEFGHJKLMNOPQRST"


def parse_sgf(text):
    """All game trees of a file. A node is {"p": properties, "k": following nodes}."""
    roots, stack, current = [], [], None
    i, n = text.index("("), len(text)

    def skip(i):
        while i < n and text[i].isspace():
            i += 1
        return i

    while i < n:
        c = text[i]
        if c == "(":
            stack.append(current)
            i += 1
        elif c == ")":
            i += 1
            if stack:
                current = stack.pop()
                if not stack:
                    current = None
        elif c == ";":
            node = {"p": {}, "k": []}
            (roots if current is None else current["k"]).append(node)
            current = node
            i += 1
        elif c.isalpha():
            j = i
            while text[j].isalpha():
                j += 1
            key = "".join(x for x in text[i:j] if x.isupper())
            i, values = skip(j), []
            while i < n and text[i] == "[":
                j, value = i + 1, []
                while text[j] != "]":
                    if text[j] == "\\":
                        j += 1
                    value.append(text[j])
                    j += 1
                values.append("".join(value))
                i = skip(j + 1)
            current["p"].setdefault(key, []).extend(values)
        else:
            i += 1
    return roots


def point(text):
    """SGF letters to 0..360 from the top left; -1 is a pass."""
    return -1 if not text or text == "tt" else (ord(text[1]) - 97) * 19 + ord(text[0]) - 97


def to_gtp(p):
    return "pass" if p < 0 else f"{COLUMNS[p % 19]}{19 - p // 19}"


def from_gtp(text):
    return -1 if text.lower() == "pass" else (19 - int(text[1:])) * 19 + COLUMNS.index(text[0].upper())


def log_odds(p, low=0.02, high=0.97):
    p = min(high, max(low, p))
    return math.log(p / (1 - p))


def arguments(description):
    parser = argparse.ArgumentParser(description=description)
    parser.add_argument("step")
    parser.add_argument("--source", help="folder with the SGF files")
    parser.add_argument("--work", default="packs-work", help="folder for the steps' results (each resumes)")
    parser.add_argument("--out", default="mobile/web/data")
    parser.add_argument("--katago", default="katago")
    parser.add_argument("--model", help="a strong KataGo network")
    parser.add_argument("--human", help="b18c384nbt-humanv0.bin.gz")
    parser.add_argument("--limit", type=int, default=0, help="only so many items, to try a step")
    args = parser.parse_args()
    os.makedirs(args.work, exist_ok=True)
    return args


class Notes:
    """A JSON file that a long step fills and that survives being stopped."""

    def __init__(self, args, name):
        self.path = os.path.join(args.work, name)
        self.data = json.load(open(self.path)) if os.path.exists(self.path) else {}

    def save(self):
        with open(self.path + ".part", "w") as f:
            json.dump(self.data, f)
        os.replace(self.path + ".part", self.path)


class KataGo:
    CONFIG = {
        "logDir": tempfile.gettempdir(), "logToStderr": "false", "logAllRequests": "false",
        "logAllResponses": "false", "numAnalysisThreads": 8, "numSearchThreadsPerAnalysisThread": 1,
        "nnMaxBatchSize": 8, "nnCacheSizePowerOfTwo": 16, "nnMutexPoolSizePowerOfTwo": 12,
        "reportAnalysisWinratesAs": "BLACK",
    }

    def __init__(self, args, human=False):
        config = tempfile.NamedTemporaryFile("w", suffix=".cfg", delete=False)
        config.write("".join(f"{k} = {v}\n" for k, v in self.CONFIG.items()))
        config.close()
        command = [args.katago, "analysis", "-config", config.name, "-model", args.model]
        if human:
            command += ["-human-model", args.human]
        self.process = subprocess.Popen(command, stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)

    def ask(self, queries, answered=None, notes=None, every=200):
        """Runs the queries; returns {id: answer} or hands each answer to answered(id, answer)."""
        def feed():
            for q in queries:
                self.process.stdin.write(json.dumps({"boardXSize": 19, "boardYSize": 19, **q}) + "\n")
            self.process.stdin.flush()

        threading.Thread(target=feed).start()
        answers, left = {}, len(queries)
        while left:
            line = self.process.stdout.readline()
            if not line:
                raise RuntimeError("KataGo stopped")
            if not line.startswith("{"):
                continue
            answer = json.loads(line)
            if "warning" in answer or answer.get("isDuringSearch"):
                continue
            left -= 1
            if "error" in answer:
                print("KataGo:", answer["error"])
            elif answered:
                answered(answer["id"], answer)
            else:
                answers[answer["id"]] = answer
            if notes and left % every == 0:
                notes.save()
                print(left, "to go", flush=True)
        return answers

    def close(self):
        self.process.kill()


def write_pack(args, name, items):
    path = os.path.join(args.out, name)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(items, f, separators=(",", ":"), ensure_ascii=False)
        f.write("\n")
    print(path, len(items), "items,", os.path.getsize(path), "bytes")


def clean(text):
    return re.sub(r"\s+", " ", text).strip()
