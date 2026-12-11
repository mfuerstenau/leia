"""The commits (CO-1 to CO-3), as the commits screen's session shows them (ADR 0140, ADR 0145).

- the commits of the shown index directory, newest first, the opened one marked, an unreadable
  `segments_N` a row after them with why; read again on request (CO-1); a picker of the index directories
  when the open path has several;
- the selected commit whole: its segments in a table, and the details of the commit or of the segment,
  whichever was chosen last: the counts, user data and files of the commit; the documents, versions,
  codec, generations, diagnostics, attributes, codec formats, field formats and files of a segment (CO-2);
- where a segment's documents are, as the view says (`documents`): the jump to them, or why there is none:
  no reader, or a segment merged away since the opened commit (DO-6 from CO-2);
- a document's segment arriving from the documents screen, with Back (CO-3, MK-1);
- the first place that needs no reader: an index opened without one shows its commits too;
- what a commit's segments suggest, measured against Lucene's TieredMergePolicy (CO-4): the hints in the
  commit's details, a segment's own in its details, and their count under the segments' head;
- the disk usage of the commit and of the segment (CO-5): their bytes by what the files hold, each group with
  its size, share and a bar of it, before the files, and what compound files and files without a size hide.

The numbers are the demo index's (docs/demo-index.md) and the test indexes' of leia-core, as `leia --rpc`
answers them.
"""

import tokens as t
from documents import section
from overview import OPENED, READER, prop
from patterns import divider
from shell import COMPACT, Shell, content, shell
from ui import (alert, badge, button, capped, cell, col, icon, mono, placeholder_row, push, row, rule, select, spinner,
                table, table_header, table_row, text, tooltip, wrapped)

WIDTH = 967
DETAILS_W = 350
LIST_W = WIDTH - DETAILS_W - 2 * 24 - 1   # 568
COMMITS_H = 41 + 4 * 32 + 2
PANES_H = 384
NO_READER = {"Open", "Commits", "Check", "Analysis", "Runtimes", "Jars", "Log"}
NO_READER_OPENED = ("demo", "Lucene 10.6.0, without a reader")

# The demo's commits: (generation, file, opened, version, segments, docs, deleted, Lucene, user data).
USER_DATA = [("docs", "500"), ("source", "demo product catalogue"), ("writer", "leia DemoIndexWriter")]
COMMITS = [(4, "segments_4", True, 13, 3, 500, 13, "10.6.0", USER_DATA),
           (3, "segments_3", False, 10, 3, 500, 0, "10.6.0", []),
           (2, "segments_2", False, 7, 2, 400, 0, "10.6.0", []),
           (1, "segments_1", False, 4, 1, 200, 0, "10.6.0", [])]

# segments_4's segments: (name, docs, base, deleted, size, Lucene, codec, compound, id).
SEGMENTS = [("_0", 200, 0, 5, "526.1 KiB", "10.6.0", "Lucene104", True, "9e78511d349288c0568a4f9860865ab2"),
            ("_1", 200, 200, 5, "328.3 KiB", "10.6.0", "Lucene104", True, "9e78511d349288c0568a4f9860865ab6"),
            ("_2", 100, 400, 3, "175.1 KiB", "10.6.0", "Lucene104", False, "9e78511d349288c0568a4f9860865aba")]
OLD_SEGMENTS = [("_0", 200, 0, 0, "526.0 KiB", "10.6.0", "Lucene104", True, "9e78511d349288c0568a4f9860865ab2")]

FILES_4 = [("_0.cfe", "1.0 KiB", "_0"), ("_0.cfs", "524.6 KiB", "_0"), ("_0.si", "351 B", "_0"),
           ("_0_1.liv", "91 B", "_0"), ("_1.cfe", "1.0 KiB", "_1"), ("_1.cfs", "326.8 KiB", "_1"),
           ("_1.si", "351 B", "_1"), ("_1_1.liv", "91 B", "_1"), ("_2.fdm", "157 B", "_2"),
           ("_2.fdt", "79.2 KiB", "_2"), ("_2.fdx", "74 B", "_2"), ("_2.fnm", "2.7 KiB", "_2")]
FILES_1 = [("_0.cfe", "1.0 KiB", "_0"), ("_0.cfs", "524.6 KiB", "_0"), ("_0.si", "351 B", "_0"),
           ("segments_1", "159 B", None)]

FORMATS = [("postings", "PerField40"), ("doc values", "PerFieldDV40"), ("stored fields", "Lucene90StoredFieldsFormat"),
           ("term vectors", "Lucene90TermVectorsFormat"), ("norms", "Lucene90NormsFormat"),
           ("points", "Lucene90PointsFormat"), ("KNN vectors", "PerFieldVectors90"),
           ("field infos", "Lucene94FieldInfosFormat"), ("segment info", "Lucene99SegmentInfoFormat"),
           ("live docs", "Lucene90LiveDocsFormat"), ("compound", "Lucene90CompoundFormat")]
FIELD_FORMATS = [("postings", "Lucene104", "binary_key, body, category, id, keywords, labels, note, published, "
                                           "tagged, tags, title, title_key, updated"),
                 ("doc values", "Lucene90", "category, checksum, location, price, quantity, rating, scores, tags, "
                                            "timestamp, weight"),
                 ("KNN vectors", "Lucene99HnswVectorsFormat", "embedding, fingerprint")]
DIAGNOSTICS = [("java.runtime.version", "25.0.4.1+1-LTS"), ("java.vendor", "Eclipse Adoptium"),
               ("lucene.version", "10.6.0"), ("os", "Linux"), ("os.arch", "amd64"), ("source", "flush"),
               ("timestamp", "1795999635850 (2026-11-30 00:47:15 UTC)")]

# leia-core's merge-hints index: 12 segments of 50, 45 of _1 and 8 of each other one deleted.
HINT_OPENED = ("merge-hints", "Lucene 10.6.0, with a reader")
HINT_COMMIT = (1, "segments_1", True, 26, 12, 600, 133, "10.6.0", [])
HINT_SEGMENTS = [(f"_{n}", 50, i * 50, 45 if n == "1" else 8, "3.3 KiB", "10.6.0", "Lucene104", False,
                  "9e78511d349288c0568a4f9860865b" + f"{i:02x}")
                 for i, n in enumerate("0123456789ab")]
MERGE_HINTS = ["133 of 600 documents deleted (23%), more than the 20% TieredMergePolicy allows by default: "
               "a merge would free about 8.9 KiB",
               "1 segment more than 20% deleted, which TieredMergePolicy favours for merging",
               "12 segments for 40.0 KiB, where TieredMergePolicy keeps at most 8 by default; "
               "12 below its floor of 16.0 MiB"]
SEGMENT_HINT = "45 of 50 documents deleted (90%), more than 20%: TieredMergePolicy favours it for merging"

# segments_4's disk usage, and _2's (CO-5): (group, size, share, fraction of the largest bar).
DISK_4 = [("compound files", "853.5 KiB", "83%", 0.83), ("stored fields", "79.4 KiB", "8%", 0.08),
          ("postings", "42.7 KiB", "4%", 0.04), ("term vectors", "30.0 KiB", "3%", 0.03),
          ("KNN vectors", "8.2 KiB", "1%", 0.01), ("doc values", "6.8 KiB", "1%", 0.01),
          ("points", "3.5 KiB", "<1%", 0.0), ("norms", "918 B", "<1%", 0.0), ("deletions", "257 B", "<1%", 0.0),
          ("other", "4.7 KiB", "<1%", 0.0)]
DISK_4_NOTES = ["2 of 3 segments in compound files, whose parts can't be told apart"]
DISK_2 = [("stored fields", "79.4 KiB", "45%", 0.45), ("postings", "42.7 KiB", "24%", 0.24),
          ("term vectors", "30.0 KiB", "17%", 0.17), ("KNN vectors", "8.2 KiB", "5%", 0.05),
          ("doc values", "6.8 KiB", "4%", 0.04), ("points", "3.5 KiB", "2%", 0.02), ("norms", "918 B", "1%", 0.01),
          ("deletions", "75 B", "<1%", 0.0), ("other", "3.6 KiB", "2%", 0.02)]
FILES_2 = [("_2.fdm", "157 B"), ("_2.fdt", "79.2 KiB"), ("_2.fdx", "74 B"), ("_2.fnm", "2.7 KiB"),
           ("_2.kdd", "2.9 KiB"), ("_2.kdi", "281 B")]

INDEXES = ["custom-codec", "custom-formats", "demo", "lucene8", "lucene9"]
MISSING_CODEC = "Missing codec: the index needs the codec 'LeiaTest', which isn't loaded"


# --- The parts --------------------------------------------------------------------------------------------
def frame(name, children, back=None, hints=False, opened=OPENED, enabled=READER, focus=None, pressed=None,
          overlays=()):
    s = Shell("Commits", opened=opened, enabled=enabled, back=back, hints=hints, focus=focus, pressed=pressed)
    return shell(name, s, content(children, width=WIDTH), actions=actions(hints), overlays=overlays)


def actions(hints=False):
    """The title bar's: read the commits again (Ctrl+R)."""
    again = button("Read again", "outline", True, "refresh-cw")
    return [capped(again, "R", 112) if hints else again]


def header(sub="demo · 4 commits · segments_4 opened", indexes=None, index=None):
    left = col("page", [text("Commits", 20, t.FG, "SemiBold", letterSpacing=-0.2), text(sub, 13, t.MUTED_FG)],
               gap=6)
    parts = [left, push()]
    if indexes:
        parts.append(row("index", [text("Index", 12, t.MUTED_FG), select(index, 200)], gap=8))
    return row("header", parts, sizingH="fill", crossAlign="min")


COMMIT_COLUMNS = [("", 24, "min"), ("Gen", 48, "max"), ("", 16, "min"), ("File", 120, "min"),
                  ("Segments", 76, "max"), ("Docs", 64, "max"), ("Deleted", 72, "max"), ("", 16, "min"),
                  ("Lucene", 80, "min"), ("User data", WIDTH - 24 - 24 - 48 - 16 - 120 - 76 - 64 - 72 - 16 - 80,
                                          "min")]


def user_data(pairs):
    return ", ".join(f"{k}={v}" for k, v in pairs)


def commit_cells(c):
    gen, file, opened, _, segs, docs, deleted, lucene, data = c
    dot = icon("circle-dot", 13, t.GREEN) if opened else text("", 12)
    return [dot, text(str(gen), 12, t.MUTED_FG), text("", 12), text(file, 12, t.FG, "SemiBold" if opened else "Regular"),
            text(str(segs), 12, t.FG), text(str(docs), 12, t.FG), text(str(deleted), 12, t.FG if deleted else t.MUTED_FG),
            text("", 12), text(lucene, 12, t.MUTED_FG),
            text(user_data(data) or "–", 12, t.MUTED_FG if data else t.FAINT_FG, textAutoResize="truncate",
                 maxLines=1)]


def unreadable_cells(file, message):
    return [icon("circle-x", 13, t.RED), text("", 12), text("", 12), text(file, 12, t.RED, "SemiBold"),
            text("", 12), text("", 12), text("", 12), text("", 12), text("", 12),
            text(message, 12, t.RED, textAutoResize="truncate", maxLines=1)]


def commits_table(commits=COMMITS, selected=0, focus=True, unreadable=(), height=COMMITS_H):
    rows = []
    for i, c in enumerate(commits):
        st = ("selected" if focus else "unfocused") if i == selected else "normal"
        rows.append(table_row(commit_cells(c), COMMIT_COLUMNS, st, padding=8))
    for j, (file, message) in enumerate(unreadable):
        i = len(commits) + j
        st = ("selected" if focus else "unfocused") if i == selected else "normal"
        rows.append(table_row(unreadable_cells(file, message), COMMIT_COLUMNS, st, padding=8))
    return table("commits", table_header(COMMIT_COLUMNS, 8), rows, width=WIDTH, height=height, focus=focus)


SEGMENT_COLUMNS = [("Name", 56, "min"), ("Docs", 56, "max"), ("Base", 56, "max"), ("Deleted", 64, "max"),
                   ("Size", 84, "max"), ("", 16, "min"), ("Lucene", 64, "min"), ("Codec", 92, "min"),
                   ("CFS", LIST_W - 24 - 56 - 56 - 56 - 64 - 84 - 16 - 64 - 92, "min")]


def segments_table(segments=SEGMENTS, selected=0, focus=False, height=PANES_H - 28):
    rows = []
    for i, (name, docs, base, deleted, size, lucene, codec, cfs, _) in enumerate(segments):
        st = ("selected" if focus else "unfocused") if i == selected else "normal"
        rows.append(table_row([text(name, 12, t.FG, "SemiBold"), text(str(docs), 12, t.FG),
                               text(str(base), 12, t.MUTED_FG), text(str(deleted), 12, t.FG if deleted else t.MUTED_FG),
                               text(size, 12, t.FG), text("", 12), text(lucene, 12, t.MUTED_FG),
                               text(codec, 12, t.MUTED_FG), text("yes" if cfs else "no", 12, t.MUTED_FG)],
                              SEGMENT_COLUMNS, st, padding=7))
    return table("segments", table_header(SEGMENT_COLUMNS, 8), rows, width=LIST_W, height=height, focus=focus)


def segments_pane(node, detail="3 · documents 0–499", hints=0):
    head = row("head", [text("Segments", 13, t.FG, "SemiBold"), text(detail, 12, t.MUTED_FG)], gap=8)
    parts = [head]
    if hints:
        # The count of the commit's merge hints (CO-4), which shows the commit's details when clicked.
        parts.append(row("merge-hints", [icon("alert-triangle", 13, t.AMBER),
                                         text(f"{hints} merge hints", 12, t.MUTED_FG)], gap=6))
    return col("segments", parts + [node], gap=8, width=LIST_W, sizingH="fixed")


def merge_hints(hints):
    """Merge hints (CO-4): each with a warning icon, the text wrapped beside it."""
    return col("merge-hints", [row(f"hint/{i}", [icon("alert-triangle", 13, t.AMBER), wrapped(h, 12, t.FG)], gap=8,
                                   sizingH="fill", crossAlign="min")
                               for i, h in enumerate(hints)], gap=6, sizingH="fill")


def disk_usage(groups, notes=(), total=None):
    """The disk usage (CO-5): a row per group, its name, a bar of its share, its size and its share; then the
    notes, muted. The bar has a cell at least for any bytes."""
    rows = []
    for name, size, share, fraction in groups:
        track = 120
        bar = {"type": "rectangle", "name": "share", "width": max(2, round(track * fraction)), "height": 6,
               "props": {"fill": t.BLUE, "cornerRadius": 3}}
        rows.append(row(f"disk/{name}", [text(name, 12, t.FG, width=104, sizingH="fixed"),
                                         row("bar", [bar], width=track, height=6, sizingH="fixed", sizingV="fixed",
                                             gap=0, fill=t.ACCENT, cornerRadius=3),
                                         cell(text(size, 12, t.MUTED_FG), 64, "max"),
                                         cell(text(share, 12, t.MUTED_FG), 30, "max")],
                        gap=8, sizingH="fill"))
    parts = [section("Disk usage", total)] + rows
    parts += [wrapped(note, 12, t.MUTED_FG) for note in notes]
    return col("disk-usage", parts, gap=4, sizingH="fill")


def pairs(items, key_width=120):
    return col("kv", [row(f"kv/{k}", [text(k, 12, t.MUTED_FG, width=key_width, sizingH="fixed"),
                                      mono(v, 12, t.FG, sizingH="fill", textAutoResize="height")], gap=8,
                          sizingH="fill") for k, v in items], gap=4, sizingH="fill")


def files(items, with_segment=True):
    lines = []
    for name, size, seg in items:
        parts = [mono(name, 12, t.FG, sizingH="fill"), text(size, 12, t.MUTED_FG)]
        if with_segment:
            parts.append(text(seg or "", 12, t.FAINT_FG, width=28, sizingH="fixed"))
        lines.append(row(f"file/{name}", parts, gap=10, sizingH="fill"))
    return col("files", lines, gap=4, sizingH="fill")


def details_box(parts, height=PANES_H):
    return col("details", parts, gap=12, width=DETAILS_W, sizingH="fixed", height=height, sizingV="fixed",
               clip=True)


def commit_details(c=COMMITS[0], file_rows=FILES_4, count="42 files · 1.0 MiB", reader=True, height=PANES_H,
                   hints=(), disk=None):
    gen, file, opened, version, segs, docs, deleted, lucene, data = c
    head = [row("name", [text(file, 16, t.FG, "SemiBold")] + ([badge("opened", "success")] if opened else []),
                gap=8),
            text(f"Generation {gen} · version {version} · Lucene {lucene}", 12, t.MUTED_FG)]
    grid = [prop("Segments", str(segs)), prop("Documents", f"{docs} · {deleted} deleted")]
    if reader:
        grid.append(prop("Reader", "the opened commit" if opened else "not the opened commit"))
    parts = [col("head", head, gap=4), col("props", grid, gap=4)]
    if hints:
        parts += [rule(), section("Merge hints"), merge_hints(hints)]
    parts += [rule(), section("User data")]
    parts.append(pairs(data, 80) if data else text("none", 12, t.FAINT_FG))
    if disk:
        parts += [rule(), disk]
    parts += [rule(), section("Files", count), files(file_rows)]
    return details_box(parts, height)


def documents_button(seg, does=True, note=None, hints=False):
    """The jump to the segment's documents (Enter), or why there is none."""
    b = button(f"Documents of {seg}", "outline", True, "file-text")
    if not does:
        b = row("disabled", [b], opacity=0.45)
    elif hints:
        b = capped(b, "⏎", 150)
    parts = [b]
    if note:
        parts.append(wrapped(note, 12, t.MUTED_FG))
    return col("jump", parts, gap=6, sizingH="fill")


def segment_details(s=SEGMENTS[1], does=True, note=None, file_rows=None, hints=False, height=PANES_H,
                    merge=(), disk=None, scrolled=False):
    name, docs, base, deleted, size, lucene, codec, cfs, sid = s
    span = f"Documents {base}–{base + docs - 1}"
    head = [row("name", [text(name, 16, t.FG, "SemiBold"), text(span, 12, t.MUTED_FG)], gap=10),
            text(f"Lucene {lucene} · codec {codec}", 12, t.MUTED_FG)]
    grid = [prop("Deleted", f"{deleted} · 0 soft-deleted"), prop("Compound", "yes" if cfs else "no"),
            prop("Blocks", "no"), prop("Size", size), prop("Sorted by", "document id (no index sort)"),
            prop("Generations", "deletes 1 · field infos – · doc values –"), prop("Overlays", "–"),
            prop("Id", sid)]
    parts = [col("head", head, gap=4), documents_button(name, does, note, hints), col("props", grid, gap=4)]
    if merge:
        parts.append(merge_hints(merge))
    parts += [rule(), section("Diagnostics"), pairs(DIAGNOSTICS),
             rule(), section("Attributes"), pairs([("Lucene90StoredFieldsFormat.mode", "BEST_SPEED")], 200),
             rule(), section("Codec formats"), pairs(FORMATS, 96),
             rule(), section("Field formats")]
    for kind, fmt, fields in FIELD_FORMATS:
        parts.append(col(f"ff/{kind}", [row("k", [text(kind, 12, t.FG, "SemiBold"), mono(fmt, 12, t.BLUE)], gap=8),
                                        wrapped(fields, 12, t.MUTED_FG)], gap=2, sizingH="fill"))
    if disk:
        parts += [rule(), disk]
    if file_rows:
        parts += [rule(), section("Files"), files(file_rows, False)]
    if scrolled:
        # Scrolled down to the disk usage: what comes before it is above the pane.
        parts = parts[parts.index(disk):] if disk else parts
    return details_box(parts, height)


def panes(left, right, height=PANES_H):
    return row("panes", [left, divider(), right], gap=24, sizingH="fill", height=height, sizingV="fixed",
               crossAlign="min")


# --- The frames -------------------------------------------------------------------------------------------
def commits(theme="zinc-dark", name="Commits"):
    """The demo: segments_4, the opened commit, selected; its details, its user data and files."""
    t.use(theme)
    return frame(name, [header(), commits_table(),
                        panes(segments_pane(segments_table()), commit_details())])


def commits_hints():
    t.use("zinc-dark")
    return frame("Commits — hints", [header(), commits_table(focus=False),
                                     panes(segments_pane(segments_table(selected=1, focus=True)),
                                           segment_details(hints=True))], hints=True)


def commits_merge_hints():
    """leia-core's merge-hints index (CO-4): its commit's three hints in its details, their count under the
    segments' head."""
    t.use("zinc-dark")
    left = segments_pane(segments_table(HINT_SEGMENTS, 0, focus=False), "12 · documents 0–599", hints=3)
    return frame("Commits — merge hints", [header("merge-hints · 1 commit · segments_1 opened"),
                                           commits_table([HINT_COMMIT]),
                                           panes(left, commit_details(HINT_COMMIT, [], "169 files · 41.1 KiB",
                                                                      hints=MERGE_HINTS))],
                 opened=HINT_OPENED)


def commits_merge_hint_segment():
    """Segment _1 of the merge-hints index: its own hint under its deletions."""
    t.use("zinc-dark")
    left = segments_pane(segments_table(HINT_SEGMENTS, 1, focus=True), "12 · documents 0–599", hints=3)
    return frame("Commits — a segment's merge hint", [header("merge-hints · 1 commit · segments_1 opened"),
                                                      commits_table([HINT_COMMIT], focus=False),
                                                      panes(left, segment_details(HINT_SEGMENTS[1],
                                                                                  merge=[SEGMENT_HINT]))],
                 opened=HINT_OPENED)


def commits_disk_usage():
    """The demo's segments_4 (CO-5): its bytes by what the files hold, after its user data and before its
    files; two of its three segments are compound, so most of the bytes can't be told apart."""
    t.use("zinc-dark")
    disk = disk_usage(DISK_4, DISK_4_NOTES, "1.0 MiB · 42 files")
    return frame("Commits — disk usage", [header(), commits_table(),
                                          panes(segments_pane(segments_table()), commit_details(disk=disk))])


def commits_disk_usage_segment():
    """Segment _2, not compound, scrolled down to its disk usage: each structure's bytes, then its files."""
    t.use("zinc-dark")
    files_2 = [(name, size, None) for name, size in FILES_2]
    disk = disk_usage(DISK_2, total="175.1 KiB · 33 files")
    return frame("Commits — a segment's disk usage",
                 [header(), commits_table(focus=False),
                  panes(segments_pane(segments_table(selected=2, focus=True)),
                        segment_details(SEGMENTS[2], file_rows=files_2, disk=disk, scrolled=True))])


def commits_segment():
    """Segment _1 of the opened commit: its documents a jump away (Enter), its formats and diagnostics."""
    t.use("zinc-dark")
    return frame("Commits — segment", [header(), commits_table(focus=False),
                                       panes(segments_pane(segments_table(selected=1, focus=True)),
                                             segment_details())])


def commits_older():
    """segments_1, an older commit: its one segment, _0, is in the opened commit too, so its documents are
    there; it says that it isn't the opened commit."""
    t.use("zinc-dark")
    left = segments_pane(segments_table(OLD_SEGMENTS, 0, focus=False), "1 · documents 0–199")
    return frame("Commits — an older commit", [header(), commits_table(selected=3),
                                               panes(left, commit_details(COMMITS[3], FILES_1, "4 files · 526.1 KiB"))])


def commits_merged():
    """A segment merged away since the opened commit: no documents, and the view says why."""
    t.use("zinc-dark")
    segs = [("_3", 120, 0, 0, "88.4 KiB", "10.6.0", "Lucene104", True, "4be1c02f7a3d9e60b1a2c3d4e5f60718")]
    rows = [(9, "segments_9", True, 31, 1, 1200, 0, "10.6.0", []),
            (7, "segments_7", False, 24, 4, 1200, 0, "10.6.0", [])]
    left = segments_pane(segments_table(segs, 0, focus=True), "4 · documents 0–1199")
    right = segment_details(segs[0], does=False, note="_3 isn't in the opened commit")
    body = [header("catalog · 2 commits · segments_9 opened"), commits_table(rows, 1, focus=False,
                                                                           height=41 + 2 * 33 + 2), panes(left, right)]
    return frame("Commits — merged away", body, opened=("catalog", "Lucene 10.6.0, with a reader"))


def commits_no_reader(name="Commits — without a reader", pressed=None, overlays=()):
    """The demo opened without a reader: the commits are all there, but no documents to jump to."""
    t.use("zinc-dark")
    left = segments_pane(segments_table(selected=1, focus=True))
    right = segment_details(does=False, note="opened without a reader: no documents to show")
    body = [header("demo · 4 commits · without a reader"), commits_table(focus=False), panes(left, right)]
    return frame(name, body, opened=NO_READER_OPENED, enabled=NO_READER, pressed=pressed, overlays=overlays)


def commits_indexes():
    """leia-core's test indexes opened as one, without a reader: the picker of the index directories; the
    one with a codec leia hasn't loaded has one commit, which can't be read."""
    t.use("zinc-dark")
    table_node = commits_table([], 0, True, [("segments_1", MISSING_CODEC)], height=41 + 33 + 2)
    why = alert("segments_1 can't be read", MISSING_CODEC + ". Add a jar with the codec and read again.", tone="error")
    body = [header("test-indexes · 5 index directories · without a reader", INDEXES, "custom-codec"), table_node,
            why]
    return frame("Commits — index directories", body, opened=("test-indexes", "5 indexes, without a reader"),
                 enabled=NO_READER)


def state_box(title, node, width, height):
    body = col("body", [node], sizingH="fill", height=height, sizingV="fixed", crossAlign="center",
               mainAlign="center")
    return col(f"state/{title}", [text(title, 12, t.MUTED_FG, "SemiBold"), body], gap=12, width=width,
               sizingH="fixed", padding=18, cornerRadius=8, fill=t.CARD, stroke=t.BORDER, strokeWeight=1,
               strokeAlign="inside")


def commits_states():
    """The commits on their way, a list that failed, a commit that failed; the jump refused, as a tooltip."""
    t.use("zinc-dark")
    w = (WIDTH - 24) / 2
    inner = w - 36
    cols = [("", 24, "min"), ("Gen", 48, "max"), ("", 16, "min"), ("File", 120, "min"), ("Docs", 64, "max"),
            ("", 16, "min"), ("Lucene", inner - 24 - 24 - 48 - 16 - 120 - 64 - 16, "min")]
    waiting = table("waiting", table_header(cols, 7),
                    [placeholder_row(cols, [0, 20, 0, 80, 36, 0, 50], padding=6) for _ in range(3)], width=inner)
    reading = row("reading", [spinner(14), text("Reading the commits…", 13, t.MUTED_FG)], gap=8)
    failed_list = alert("The commits can't be listed",
                        "No runtime reads this index: it was written by Lucene 8.11, which lucene9 reads, and "
                        "lucene9 isn't installed.", [button("Install runtimes", "outline", True, "package")])
    failed_commit = alert("segments_3 can't be read", "read past EOF: NIOFSIndexInput(path=\"_1.si\")",
                          [button("Read again", "outline", True, "refresh-cw")])
    refused = col("refused", [row("b", [button("Documents of _3", "outline", True, "file-text")], opacity=0.45),
                              tooltip("_3 isn't in the opened commit", 240)], gap=8)
    grid = col("grid", [
        row("a", [state_box("On their way", col("w", [reading, waiting], gap=12), w, 150),
                  state_box("The list failed", failed_list, w, 150)], gap=24, crossAlign="min"),
        row("b", [state_box("The commit failed", failed_commit, w, 110),
                  state_box("No documents to jump to (SH-2)", refused, w, 110)], gap=24, crossAlign="min")],
        gap=24)
    head = col("page", [text("Commits", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("The commits on their way, a list or a commit failed, a jump refused", 13,
                             t.MUTED_FG)], gap=6, sizingH="fill")
    return frame("Commits — states", [head, grid])


def commits_from_documents():
    """From document 250 on the documents screen, Go to › Commit of segment _1: the opened commit with _1
    selected and its details; Back returns to the document."""
    t.use("zinc-dark")
    return frame("Commits — from the documents", [header(), commits_table(focus=False),
                                                  panes(segments_pane(segments_table(selected=1, focus=True)),
                                                        segment_details())], back="Documents")


def commits_compact():
    """Below the compact width: fewer columns, the details below the segments."""
    t.use("zinc-dark")
    width = 600
    cols = [("", 24, "min"), ("Gen", 40, "max"), ("", 12, "min"), ("File", 110, "min"), ("Docs", 56, "max"),
            ("Deleted", 64, "max"), ("", 12, "min"), ("Lucene", width - 24 - 24 - 40 - 12 - 110 - 56 - 64 - 12, "min")]
    rows = [table_row([icon("circle-dot", 13, t.GREEN) if c[2] else text("", 12), text(str(c[0]), 12, t.MUTED_FG),
                       text("", 12), text(c[1], 12, t.FG), text(str(c[5]), 12, t.FG), text(str(c[6]), 12, t.FG),
                       text("", 12), text(c[7], 12, t.MUTED_FG)], cols,
                      "unfocused" if i == 0 else "normal", padding=7) for i, c in enumerate(COMMITS)]
    commits_node = table("commits", table_header(cols, 7), rows, width=width)
    seg_cols = [("Name", 56, "min"), ("Docs", 56, "max"), ("Base", 56, "max"), ("Deleted", 64, "max"),
                ("", 16, "min"), ("Size", width - 24 - 56 - 56 - 56 - 64 - 16, "min")]
    seg_rows = [table_row([text(s[0], 12, t.FG, "SemiBold"), text(str(s[1]), 12, t.FG), text(str(s[2]), 12, t.MUTED_FG),
                           text(str(s[3]), 12, t.FG), text("", 12), text(s[4], 12, t.FG)], seg_cols,
                          "selected" if i == 1 else "normal", padding=7) for i, s in enumerate(SEGMENTS)]
    segs = table("segments", table_header(seg_cols, 7), seg_rows, width=width, focus=True)
    details = col("details", [row("name", [text("_1", 16, t.FG, "SemiBold"), text("Documents 200–399", 12, t.MUTED_FG)],
                                  gap=10),
                              documents_button("_1"),
                              col("props", [prop("Deleted", "5 · 0 soft-deleted"), prop("Size", "328.3 KiB")], gap=4)],
                  gap=12, sizingH="fill")
    head = col("page", [text("Commits", 20, t.FG, "SemiBold", letterSpacing=-0.2),
                        text("demo · 4 commits · segments_4 opened", 13, t.MUTED_FG)], gap=6)
    body = content([head, commits_node, segs, divider(vertical=False), details], compact=True)
    s = Shell("Commits", collapsed=True, opened=OPENED, enabled=READER)
    return shell("Commits — compact", s, body, actions=actions(), size=(COMPACT + 56 + 40, 1000), compact=True)


FRAMES = [
    ("commits", commits),
    ("commits-zinc-light", lambda: commits("zinc-light", "Commits, zinc light")),
    ("commits-nord", lambda: commits("nord", "Commits, Nord")),
    ("commits-hints", commits_hints),
    ("commits-segment", commits_segment),
    ("commits-merge-hints", commits_merge_hints),
    ("commits-merge-hint-segment", commits_merge_hint_segment),
    ("commits-disk-usage", commits_disk_usage),
    ("commits-disk-usage-segment", commits_disk_usage_segment),
    ("commits-older", commits_older),
    ("commits-merged", commits_merged),
    ("commits-no-reader", commits_no_reader),
    ("commits-indexes", commits_indexes),
    ("commits-states", commits_states),
    ("commits-from-documents", commits_from_documents),
    ("commits-compact", commits_compact),
]
