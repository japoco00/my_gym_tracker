"""Builds the app's read-only exercise library from hasaneyldrm/exercises-dataset (pinned commit).

    python tools/exdb/build_library.py [--thumbs] [--preview OUT.html] [--strong STRONG.csv]

Always writes app/src/main/assets/exdb/library.json (committed). Names follow Strong's style
("Bench Press (Barbell)"); overrides.json (keyed by upstream id) holds the hand curation.
  --thumbs   download the 180x180 thumbnails into app/src/main/assets/exdb/thumbs/<id>.jpg
             (gitignored: the media is (c) Gym visual, see NOTICE.md upstream; the app falls
             back to the remote image when a thumbnail is missing)
  --preview  HTML page of every upstream row and what happened to it, for curating
  --strong   report which exercise names of a Strong CSV export link to the library
"""
import argparse
import csv
import hashlib
import json
import re
import sys
import urllib.request
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

UPSTREAM_SHA = "7455efae41b330c265e7cd4b78dfa848e7ce5ebd"
RAW = f"https://raw.githubusercontent.com/hasaneyldrm/exercises-dataset/{UPSTREAM_SHA}/"

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
CACHE = HERE / ".cache" / f"exercises-{UPSTREAM_SHA[:7]}.json"
ASSET_DIR = ROOT / "app" / "src" / "main" / "assets" / "exdb"
THUMBS = ASSET_DIR / "thumbs"

CATEGORIES = {"CHEST", "BACK", "SHOULDERS", "BICEPS", "TRICEPS", "FOREARMS", "LEGS", "GLUTES", "CORE",
              "FULL_BODY", "CARDIO", "OTHER"}
TRACKING = {"WEIGHT_REPS", "REPS", "DURATION"}

# equipment -> (name prefix to strip, Strong-style label or None)
EQUIPMENT = {
    "barbell": (r"(olympic )?barbell", "Barbell"),
    "olympic barbell": (r"(olympic )?barbell", "Barbell"),
    "ez barbell": (r"ez[- ]?bar(bell)?", "EZ Bar"),
    "trap bar": (r"trap bar", "Trap Bar"),
    "dumbbell": (r"dumbbells?", "Dumbbell"),
    "cable": (r"cable", "Cable"),
    "leverage machine": (r"(lever|assisted)", "Machine"),
    "sled machine": (r"sled", "Machine"),
    "smith machine": (r"smith( machine)?", "Smith Machine"),
    "band": (r"band", "Band"),
    "resistance band": (r"resistance band", "Band"),
    "kettlebell": (r"kettlebell", "Kettlebell"),
    "weighted": (r"weighted", "Weighted"),
    "stability ball": (r"(exercise|stability) ball", "Stability Ball"),
    "bosu ball": (r"bosu ball", "Bosu Ball"),
    "medicine ball": (r"medicine ball", "Medicine Ball"),
    "assisted": (r"assisted", "Assisted"),
    "roller": (r"roller", "Foam Roller"),
    "wheel roller": (r"wheel", "Ab Wheel"),
    "tire": (None, None),
    "hammer": (None, None),
    "rope": (None, None),
    "body weight": (r"bodyweight", None),
}
BARBELL_EQUIPMENT = {"barbell", "olympic barbell", "ez barbell", "trap bar"}
NO_LOAD_EQUIPMENT = {"body weight", "weighted", "band", "resistance band", "stability ball", "bosu ball", "wheel roller", "rope"}

TYPOS = {
    "sitted": "seated", "peacher": "preacher", "keens": "knees", "rollerer": "roller", "squad": "quad",
    "revers": "reverse", "rollerout": "rollout", "depresor": "depressor", "flyes": "fly", "flys": "fly",
    "tricep": "triceps", "biceps curl": "bicep curl", "cross-over": "crossover", "hook.": "hook",
}
PLURALS = {
    "squats": "squat", "lunges": "lunge", "raises": "raise", "curls": "curl", "crunches": "crunch",
    "kickbacks": "kickback", "deadlifts": "deadlift", "push-ups": "push-up", "pull-ups": "pull-up",
    "chin-ups": "chin-up", "sit-ups": "sit-up", "dips": "dip", "rows": "row", "shrugs": "shrug",
    "presses": "press", "extensions": "extension", "crossovers": "crossover", "thrusts": "thrust",
    "twists": "twist", "kicks": "kick", "bends": "bend", "burpees": "burpee", "jumps": "jump",
}
# hyphenated words Strong writes as two words
SPLIT_HYPHEN = {"push-up", "pull-up", "chin-up", "sit-up", "step-up", "muscle-up", "bent-over", "close-grip",
                "wide-grip", "curl-up", "get-up", "body-up", "pull-in", "elbow-to-knee", "side-to-side"}
# AP-style: short function words stay lowercase ("Calf Press on Leg Press"), longer ones are capitalised
SMALL = {"a", "an", "and", "as", "at", "by", "for", "in", "of", "off", "on", "or", "the", "to", "vs", "via", "with"}
UPPER = {"ez", "jm", "sz", "v", "t", "l", "w", "y"}
VARIANT_MARKERS = [r"\((male|female)\)", r"\b(male|female)$", r"\((back|side) pov\)", r"\bv\. ?\d+\b",
                   r"\(with arm blaster\)", r"\(equipment\)"]

TARGET_CATEGORY = {
    "pectorals": "CHEST", "serratus anterior": "CHEST", "lats": "BACK", "upper back": "BACK", "traps": "BACK",
    "spine": "BACK", "delts": "SHOULDERS", "biceps": "BICEPS", "triceps": "TRICEPS", "forearms": "FOREARMS",
    "quads": "LEGS", "hamstrings": "LEGS", "calves": "LEGS", "adductors": "LEGS", "abductors": "LEGS",
    "glutes": "GLUTES", "abs": "CORE", "cardiovascular system": "CARDIO", "levator scapulae": "OTHER",
}
LEGS_PATTERN = re.compile(r"\b(squat|lunge|leg press|step up|pistol|split|sissy|hack|deadlift)\b", re.I)
FULL_BODY_PATTERN = re.compile(r"\b(clean(?! grip)|snatch|thruster|burpee|swing|get up|jerk|farmers? walk)\b", re.I)
HOLD_PATTERN = re.compile(r"\b(plank|hold|isometric|stretch|wall sit|l-sit|side bridge|dead hang)\b", re.I)


def key(name):
    """Match key: case and punctuation ignored, so "Push-Up" == "Push Up". Twin of ExerciseLibrary.key in the app."""
    return re.sub(r"[^a-z0-9°]", "", name.lower())


def title_word(word, first):
    if word in SPLIT_HYPHEN:
        return " ".join(p[:1].upper() + p[1:] for p in word.split("-"))
    if "-" in word:
        return "-".join(title_word(p, True) for p in word.split("-"))
    if word in UPPER:
        return word.upper()
    if word in SMALL and not first:
        return word
    return word[:1].upper() + word[1:]


def title_case(text):
    segments = []
    for n, seg in enumerate(text.split(" - ")):
        words = seg.split()
        segments.append(" ".join(title_word(w, i == 0 and (n == 0 or w not in SMALL)) for i, w in enumerate(words)))
    return " - ".join(segments)


def clean_name(raw, equipment):
    name = raw.lower().replace("в°", "°").replace("45 degrees", "45°").strip()
    variant = False
    for marker in VARIANT_MARKERS:
        if re.search(marker, name):
            variant = True
            name = re.sub(marker, "", name)
    for typo, fix in TYPOS.items():
        name = re.sub(rf"(?<![\w-]){re.escape(typo)}(?![\w-])", fix, name)
    for plural, single in PLURALS.items():
        name = re.sub(rf"(?<![\w-]){re.escape(plural)}(?![\w-])", single, name)
    prefix, label = EQUIPMENT.get(equipment, (None, None))
    name = name.replace("exercise ball", "stability ball")
    if prefix:
        name = re.sub(rf"^{prefix} ", "", name)
        if label:  # equipment left mid-name ("hyght dumbbell fly", "crunch (on stability ball)"): the label says it
            name = re.sub(rf"(?<![\w-])((on|with|over|off)( a)? )?{prefix}(?![\w-])", "", name)
            name = re.sub(r"\(\s*,?\s*\)|(?<=\()\s*,\s*", "", name)
    if equipment == "leverage machine" and raw.lower().startswith("assisted"):
        label = "Assisted"
    name = re.sub(r"\s*-?\s*\(([^)]*)\)", r" - \1", name)   # (kneeling) -> " - kneeling"
    name = re.sub(r"\s+", " ", name).strip(" -")
    name = title_case(name)
    return (f"{name} ({label})" if label else name), variant


def category_of(row, name):
    if FULL_BODY_PATTERN.search(name):
        return "FULL_BODY"
    cat = TARGET_CATEGORY.get(row["target"], "OTHER")
    if cat == "GLUTES" and LEGS_PATTERN.search(name):
        return "LEGS"
    return cat


def tracking_of(row, name, category):
    if category == "CARDIO" or HOLD_PATTERN.search(name) or row["equipment"] == "roller":
        return "DURATION"
    if row["equipment"] in NO_LOAD_EQUIPMENT:
        return "REPS"
    return "WEIGHT_REPS"


def media_of(row):
    stem = Path(row["image"]).stem
    if row["image"] != f"images/{stem}.jpg" or row["gif_url"] != f"videos/{stem}.gif":
        sys.exit(f"{row['id']}: image/gif paths don't share a stem: {row['image']} {row['gif_url']}")
    return stem


def check_overrides(rows, overrides):
    unknown = set(overrides) - {r["id"] for r in rows}
    if unknown:
        sys.exit(f"overrides for unknown ids: {sorted(unknown)}")
    for rid, o in overrides.items():
        if o.get("category", "CHEST") not in CATEGORIES or o.get("tracking", "REPS") not in TRACKING:
            sys.exit(f"override {rid}: bad category/tracking {o}")


def build(rows, overrides):
    """Every upstream row with its cleaned fields and a status: kept, or merged (variant/duplicate/weighted) into another."""
    check_overrides(rows, overrides)
    out = []
    for r in rows:
        o = overrides.get(r["id"], {})
        if o.get("drop"):
            continue
        name, variant = clean_name(r["name"], r["equipment"])
        name = o.get("name", name)
        cat = o.get("category") or category_of(r, name)
        out.append({
            "id": r["id"], "raw": r["name"], "name": name, "aliases": list(o.get("aliases", [])),
            "curated": "name" in o, "equipment": r["equipment"], "target": r["target"],
            "secondary": r["secondary_muscles"], "category": cat,
            "tracking": o.get("tracking") or tracking_of(r, name, cat),
            "barbell": r["equipment"] in BARBELL_EQUIPMENT, "variant": variant,
            "stretch": "stretch" in r["name"].lower(), "media": media_of(r),
            "steps": r["instruction_steps"]["en"], "status": "kept", "into": None,
        })
    groups = defaultdict(list)
    for e in out:
        groups[key(e["name"])].append(e)
    for same in groups.values():
        same.sort(key=lambda e: (e["variant"], e["id"]))
        for e in same[1:]:
            e["status"], e["into"] = ("variant" if e["variant"] else "duplicate"), same[0]["id"]
            same[0]["aliases"] += e["aliases"]
    # "X (Weighted)" folds into bodyweight "X": REPS tracking already logs an optional added load
    kept = {key(e["name"]): e for e in out if e["status"] == "kept"}
    for e in out:
        if e["status"] == "kept" and e["name"].endswith(" (Weighted)"):
            base = kept.get(key(e["name"][: -len(" (Weighted)")]))
            if base:
                e["status"], e["into"] = "weighted", base["id"]
                base["aliases"] += [e["name"]] + e["aliases"]
    owner = {}
    for e in out:
        if e["status"] != "kept":
            continue
        seen, aliases = {key(e["name"])}, []
        for a in e["aliases"]:
            if key(a) not in seen:
                seen.add(key(a))
                aliases.append(a)
        e["aliases"] = aliases
        for k in seen:
            if owner.setdefault(k, e["id"]) != e["id"]:
                sys.exit(f"name/alias '{k}' used by both {owner[k]} and {e['id']}")
    return out


def asset_entry(e):
    return {
        "id": e["id"], "name": e["name"], "aliases": e["aliases"], "category": e["category"],
        "tracking": e["tracking"], "barbell": e["barbell"], "target": e["target"].title(),
        "secondary": [m.title() for m in e["secondary"]], "steps": e["steps"], "media": e["media"],
    }


def write_asset(entries):
    lines = [json.dumps(asset_entry(e), ensure_ascii=False, separators=(",", ":")) for e in entries if e["status"] == "kept"]
    version = hashlib.sha256("\n".join(lines).encode()).hexdigest()[:12]
    ASSET_DIR.mkdir(parents=True, exist_ok=True)
    with open(ASSET_DIR / "library.json", "w", encoding="utf-8", newline="\n") as fh:
        fh.write(f'{{"version":"{version}","source":"{UPSTREAM_SHA}","entries":[\n' + ",\n".join(lines) + "\n]}\n")
    return version, len(lines)


def fetch(url):
    with urllib.request.urlopen(url, timeout=60) as resp:
        return resp.read()


def upstream_rows():
    if not CACHE.exists():
        print("downloading", RAW + "data/exercises.json")
        CACHE.parent.mkdir(parents=True, exist_ok=True)
        CACHE.write_bytes(fetch(RAW + "data/exercises.json"))
    return json.loads(CACHE.read_text(encoding="utf-8"))


def download_thumbs(entries):
    THUMBS.mkdir(parents=True, exist_ok=True)
    todo = [e for e in entries if e["status"] == "kept" and not (THUMBS / f"{e['id']}.jpg").exists()]

    def one(e):
        (THUMBS / f"{e['id']}.jpg").write_bytes(fetch(f"{RAW}images/{e['media']}.jpg"))

    with ThreadPoolExecutor(16) as pool:
        list(pool.map(one, todo))
    print(f"thumbs: {len(todo)} downloaded into {THUMBS.relative_to(ROOT)}")


def strong_report(entries, strong_csv):
    index = {key(n): e for e in entries if e["status"] == "kept" for n in [e["name"]] + e["aliases"]}
    with open(strong_csv, encoding="utf-8-sig") as fh:
        sets = Counter(r["Exercise"].strip() for r in csv.DictReader(fh))
    hit = {n: index[key(n)]["name"] for n in sets if key(n) in index}
    print(f"Strong: {len(hit)}/{len(sets)} names link, {sum(sets[n] for n in hit)}/{sum(sets.values())} sets",
          "| unlinked:", [n for n, _ in sets.most_common() if n not in hit])
    return {"label": "Your Strong history", "unit": "sets", "all": sets.most_common(), "hit": hit,
            "hitN": sum(sets[n] for n in hit), "allN": sum(sets.values())}


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--thumbs", action="store_true")
    parser.add_argument("--preview", type=Path)
    parser.add_argument("--strong", type=Path)
    args = parser.parse_args()

    overrides = json.loads((HERE / "overrides.json").read_text(encoding="utf-8"))
    entries = build(upstream_rows(), {k: v for k, v in overrides.items() if not k.startswith("_")})
    version, count = write_asset(entries)
    kept = [e for e in entries if e["status"] == "kept"]
    print(f"library.json: {count} entries, version {version}")
    print("status:", dict(Counter(e["status"] for e in entries)))
    print("categories:", Counter(e["category"] for e in kept).most_common())
    print("tracking:", Counter(e["tracking"] for e in kept).most_common())
    match = [strong_report(entries, args.strong)] if args.strong else []
    if args.thumbs:
        download_thumbs(entries)
    if args.preview:
        page = ((HERE / "preview.html").read_text(encoding="utf-8")
                .replace("__SHA__", UPSTREAM_SHA[:7]).replace("__RAW__", RAW)
                .replace("__DATA__", json.dumps(entries, ensure_ascii=False))
                .replace("__MATCH__", json.dumps(match, ensure_ascii=False)))
        args.preview.write_text(page, encoding="utf-8")
        print("preview:", args.preview)


if __name__ == "__main__":
    main()
