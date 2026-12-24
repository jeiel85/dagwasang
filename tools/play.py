"""Plays the game by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
The sweets taken are read back from the app's own save, so a tap that only looks right does not pass.
"""
import re, subprocess, sys, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.dagwasang.debug"; D = 2.625
OUT.mkdir(parents=True, exist_ok=True)

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true")
def picks(): m = re.search(r'name="log">([^<]*)<', save()); return [int(k) for k in m[1].split(",")] if m and m[1] else []
def number(): m = re.search(r'name="table" value="(\d+)"', save()); return int(m[1]) if m else 1
def screen(tries=3):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the game: it is told to wait, and the screen is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m or not tries: return xml
    x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1)
    return screen(tries - 1)
def drag(a, b, ms=260): sh(f"input swipe {int(a[0])} {int(a[1])} {int(b[0])} {int(b[1])} {ms}"); time.sleep(.5)
def tap(p): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(.7)
def check(ok, what, seconds=6):
    """ok may be a function: it is then asked again for a few seconds. The game writes its save a moment after the screen shows the change,
    and on a slow emulator that moment can outlast the pause after a tap."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.5); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok: shot("failed"); raise SystemExit(what)
BULB = "하나 올려 주기"; W = 1080; bar, gap = 60 * D, 20 * D; top, low = 128, 63
def measure(xml):
    """Where things are is taken from the game's own screen: the bars of the emulator are not always there, and then everything lies a little lower."""
    global top, low, H, bulb, again
    b = re.search(rf'content-desc="{BULB}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml); t = re.search(r'text="\d+번째 [^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if b and t and abs((int(b[1]) + int(b[3])) / 2 - (W - 40 * D)) < 4:
        low = round(2400 - 30 * D - (int(b[2]) + int(b[4])) / 2); top = round((int(t[2]) + int(t[4])) / 2 - 30 * D)
    H = 2400 - top - low; bulb = (W - 16 * D - 24 * D, 2400 - low - 30 * D); again = (bulb[0] - 48 * D, bulb[1])
    print("bars", top, low, flush=True)
def start(table=None):
    sh(f"am force-stop {PKG}")
    if table:
        xml = f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><int name="table" value="{table}" /></map>'
        subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/play.xml'"], input=xml.encode(), check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.dagwasang.ui.MainActivity"); began = time.time()
    while "번째 다과상" not in screen():
        if time.time() - began > 40: check(False, "the game came up")
    time.sleep(1); measure(screen())

adb("install", "-r", DEBUG)
sh("settings put global hide_error_dialogs 1")  # dialogs about other apps of the emulator would cover the game
sh("cmd overlay enable com.android.internal.systemui.navbar.gestural || true"); time.sleep(3)
def settle(limit=90):
    """For a minute or so after the emulator says it is up it is still busy starting its own apps, and a touch or a save can then come seconds late.
    The game is started once the processors are mostly idle; after `limit` seconds it is started anyway. How idle they were is said either way."""
    def idle():
        try: a = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]; time.sleep(2); b = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]
        except (ValueError, subprocess.CalledProcessError): return None
        d = [y - x for x, y in zip(a, b)]; return d[3] / max(1, sum(d))
    began = time.time(); share = idle()
    while share is not None and share < .6 and time.time() - began < limit: time.sleep(3); share = idle()
    print("how busy the emulator is could not be read" if share is None else f"the emulator was {share:.0%} idle after {time.time() - began:.0f} s", flush=True)
settle(); start()

def bare(xml):
    """The sweets that can be taken, as the screen names them for a screen reader: name, middle, left top corner."""
    return [(m[1], ((int(m[2]) + int(m[4])) / 2, (int(m[3]) + int(m[5])) / 2), (int(m[2]), int(m[3]))) for m in re.finditer(r'content-desc="([^"]*) 다식"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)]
def tray(xml):
    """The names of the sweets on the tray, as the screen tells them."""
    m = re.search(r'content-desc="다식 \d+개가 남았어요\. 소반에는 ([^"]*) 다식이 있어요"', xml)
    return m[1].split(", ") if m else []
def best(xml, limit=3):
    """A sweet to take by touch: of a kind whose three can be made from what waits and what lies bare; with [limit] 2, of a kind that makes no three."""
    lying, waiting = bare(xml), tray(xml)
    def worth(s): on, free = waiting.count(s[0]), sum(1 for b in lying if b[0] == s[0]); return on * 10 + free if (on + free >= 3 if limit == 3 else on < 1) else -1
    pick = max(lying, key=worth, default=None)
    return pick if pick and worth(pick) >= 0 else None

shot("1-start")
xml = screen(); end = time.time() + 10
while len(bare(xml)) < 3 and time.time() < end: time.sleep(.5); xml = screen()  # the names can come a moment after the picture
first = bare(xml)
check(len(first) >= 3 and not tray(xml), f"{len(first)} sweets that can be taken have their names, and the tray is empty")
tap(first[0][1]); check(lambda: len(picks()) == 1 and tray(screen()) == [first[0][0]], f"a tap took a {first[0][0]} sweet to the tray"); one = picks()
# The first table: three sweets across and four down, and a second layer half a sweet in. Under a sweet of the second layer lies one of the first,
# and its corner shows: the same arithmetic as the screen's.
side = min((W - 2 * gap) / 3, (H - bar - 104 * D - bar - gap / 2) / (4 + 3 * .07), 88 * D); left = W / 2 - 6 * side / 4; up = top + (bar + gap / 2 + H - bar - 104 * D) / 2 - 8 * side / 4 + 1.5 * .07 * side
def cell(corner): x = round((corner[0] - left) / (side / 2)); layer = x % 2; return x, round((corner[1] - up + layer * .07 * side) / (side / 2)), layer
cells = {cell(b[2]) for b in bare(xml)}
under = next(((x - 1, y - 1) for x, y, layer in sorted(cells) if layer == 1 and (x - 2, y - 2, 1) not in cells), None)
check(under is not None, "a sweet of the second layer was found by its place")
tap((left + (under[0] + .5) * side / 2, up + (under[1] + .5) * side / 2)); check(picks() == one, "a sweet that lies under another stays where it is")
tap(again); check(lambda: picks() == [] and not tray(screen()), "the sweet was put back")
tap(bulb); tap(bulb); check(lambda: len(picks()) == 2, "help took two sweets"); two = picks()
start(); check(picks() == two and len(tray(screen())) == 2, "the tray is as it was after a restart")
touched = 0
for k in range(40):
    xml = screen()
    if "다음 다과상으로" in xml: break
    pick = best(xml)
    if pick: tap(pick[1]); touched += 1
    else: tap(bulb)   # nothing safe to take: help knows a way
    if k == 3: shot("2-serving")
check(lambda: "다음 다과상으로" in screen() and len(picks()) == 12, f"the first table was served, {touched} of its sweets by touch")
check(touched >= 3, "some of them by touch")
time.sleep(3); shot("3-done")
tap((540, 2400 - low - 24 * D - 28 * D)); time.sleep(1.5); check(lambda: number() == 2, "the next table came")

# A tray filled with sweets that make no three.
start(7)
for _ in range(12):
    xml = screen()
    if len(tray(xml)) >= 7: break
    waiting = tray(xml); pick = next((b for b in bare(xml) if waiting.count(b[0]) < 2), None)
    if not pick: break
    tap(pick[1])
xml = screen(); check(lambda: len(picks()) >= 7, "the save has caught up with the tray"); full = picks()
check(len(tray(xml)) == 7 and "소반이 가득 찼어요" in xml, "seven sweets that make no three fill the tray, and the screen says so")
shot("full-tray")
tap(bare(xml)[0][1]); check(picks() == full, "a full tray takes no more")
tap(bulb); check(lambda: picks() == full[:-1], "help put the last sweet back")
tap(again); check(lambda: picks() == full[:-2], "and so did the button for it")

for k in (2, 7, 12, 16, 22, 34):
    start(k)
    for _ in range(7): tap(bulb)
    shot(f"table-{k:02d}")
start(14); tap((1080 - 8 * D - 24 * D, top + 30 * D)); time.sleep(6); shot("4-album")
for size in ("2400x1080", "1080x420", "420x1080"):  # a phone on its side, and a sliver of a split screen both ways
    sh(f"wm size {size}"); time.sleep(3); start(21); shot(f"size-{size}")
    w, h = map(int, size.split("x"))
    for x, y in ((.3, .6), (.7, .8), (.5, .5)): tap((x * w, y * h))
sh("wm size reset"); time.sleep(3); start(23)
print(sh(f"monkey -p {PKG} -s 7 --throttle 15 --pct-touch 45 --pct-motion 45 --pct-rotation 5 --pct-syskeys 0 --pct-appswitch 5 --ignore-security-exceptions 3000 2>&1 | tail -3"))
sh("cmd statusbar collapse")  # the monkey sometimes leaves the shade of the system open over the game
# Other apps on the emulator crash too, so keep every trace but judge only by this game's.
crashes = adb("logcat", "-b", "crash", "-d"); (OUT / "crashes.txt").write_text(crashes, "utf-8")
check(f"Process: {PKG}" not in crashes and f">>> {PKG} <<<" not in crashes, "the game never crashed"); print(adb("logcat", "-d", "-s", "Dagwasang:W")[-300:])
sh("input keyevent 3"); time.sleep(1)  # home first: what the monkey left open is not in the way of the next start
adb("install", "-r", RELEASE); sh("am start -n com.jeiel85.dagwasang/.ui.MainActivity")
check(lambda: "com.jeiel85.dagwasang/" in sh("dumpsys activity activities | grep topResumed || true"), "the shrunk release build runs", 30); time.sleep(3); shot("5-release")
