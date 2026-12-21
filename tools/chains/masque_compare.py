"""Trames CI: usque (the app's MASQUE core) against Xray's own MASQUE client on
real WARP with one account. Prints a table; fails only if usque itself fails,
because Xray's client is not used by the app yet.
usage: masque_compare.py <usque> <xray> <driver.jar> <profile.json>"""
import json, os, signal, statistics, subprocess, sys, time

USQUE, X, JAR, PROFILE = [os.path.abspath(a) for a in sys.argv[1:5]]
os.makedirs("/tmp/cmp", exist_ok=True); os.chdir("/tmp/cmp")
PORT, UP = 11300, 11380
java = lambda *a: subprocess.run(["java", "-cp", JAR, "LiveTestKt", *a], check=True, capture_output=True, text=True).stdout

def curl(url, t, *extra):
    r = subprocess.run(["curl", "-sS", "--max-time", str(t), "--socks5-hostname", f"u:p@127.0.0.1:{PORT}", *extra, url],
                       capture_output=True, text=True)
    return r.returncode, r.stdout
def warp(t=5):
    c, o = curl("https://www.cloudflare.com/cdn-cgi/trace", t)
    return c == 0 and ("warp=on" in o or "warp=plus" in o)
def wait_warp(limit, t=4):
    t0 = time.time()
    while time.time() - t0 < limit:
        if warp(t): return time.time() - t0
        time.sleep(0.2)
    return None
def command(engine, tr, up=False):
    if engine == "usque":
        return [USQUE] + java("args", PROFILE, tr, "443", str(PORT), "u", "p").split("\n")[:-1]
    cfg = f"/tmp/cmp/x-{tr}{'-up' if up else ''}.json"
    open(cfg, "w").write(java("xraymasque", PROFILE, tr, str(PORT), *([str(UP)] if up else [])))
    return [X, "run", "-c", cfg]
def start(cmd, log):
    return subprocess.Popen(cmd, stdout=open(log, "w"), stderr=subprocess.STDOUT,
                            env={**os.environ, "TRAMES_CLASSIC_KEX": "1"})
def stop(p):
    t0 = time.time(); p.send_signal(signal.SIGTERM)
    try: p.wait(10)
    except subprocess.TimeoutExpired: p.kill(); p.wait()
    return time.time() - t0
def tail(log, n=8): print("      " + "\n      ".join(open(log).read().splitlines()[-n:]), flush=True)
s = lambda v: "never" if v is None else f"{v:.1f} s"

bad = 0
for tr in ("h3", "h2"):
    speeds = {"usque": [], "xray": []}; ups = {"usque": [], "xray": []}
    for engine in ("usque", "xray"):
        cmd, log, fail0 = command(engine, tr), f"/tmp/cmp/{engine}-{tr}.log", bad
        print(f"== {engine} {tr}", flush=True)
        time.sleep(5)
        times = []
        for n in range(6):  # stop with SIGTERM and start again at once
            p = start(cmd, log); times.append(wait_warp(30)); stop(p)
        ok = [t for t in times if t is not None]
        print(f"   start to first request, 6 immediate restarts: {len(ok)}/6 ok, " + ", ".join(s(t) for t in times), flush=True)
        if engine == "usque" and len(ok) < 6: bad += 1
        if len(ok) < 6: tail(log)
        p = start(cmd, log); up = wait_warp(30)
        if up is None: print("   no connection, skipping the rest"); tail(log, 15); stop(p); continue
        r = subprocess.run([sys.executable, sys.path[0] + "/../usque/udp_check.py", str(PORT), "u", "p"], capture_output=True, text=True)
        print("   UDP: " + (r.stdout.strip() if r.returncode == 0 else "FAIL " + r.stderr.strip()[-200:]), flush=True)
        time.sleep(75)
        t0 = time.time(); w = warp(15)
        print(f"   after 75 s idle: {'ok' if w else 'FAIL'} in {time.time()-t0:.1f} s", flush=True)
        fw = ["sudo", "iptables", "-I", "OUTPUT", "-d", "162.159.192.0/18", "-j", "DROP"]
        subprocess.run(fw, check=True); time.sleep(45); fw[2] = "-D"; subprocess.run(fw, check=True)
        print(f"   network cut for 45 s, back after: {s(wait_warp(90))}, process alive: {p.poll() is None}", flush=True)
        stop(p)
    for n in range(3):  # speed, taking turns
        for engine in ("usque", "xray"):
            p = start(command(engine, tr), f"/tmp/cmp/speed-{engine}-{tr}.log")
            if wait_warp(30) is not None:
                c, o = curl("https://speed.cloudflare.com/__down?bytes=50000000", 60, "-o", "/dev/null", "-w", "%{http_code} %{speed_download}")
                code, v = o.split()
                if c == 0 and code == "200": speeds[engine].append(float(v) * 8 / 1e6)
                else: print(f"   {engine} download: curl {c}, HTTP {code}")
                subprocess.run("head -c 20000000 /dev/zero > /tmp/cmp/up.bin", shell=True)
                c, o = curl("https://speed.cloudflare.com/__up", 60, "-o", "/dev/null", "-w", "%{http_code} %{speed_upload}", "--data-binary", "@/tmp/cmp/up.bin")
                code, v = o.split()
                if c == 0 and code == "200": ups[engine].append(float(v) * 8 / 1e6)
                else: print(f"   {engine} upload: curl {c}, HTTP {code}")
            stop(p); time.sleep(3)
    for d, name in ((speeds, "download"), (ups, "upload")):
        print(f"== {tr} {name}, Mbit/s: " + "; ".join(f"{e} median {statistics.median(v):.0f} ({', '.join(f'{x:.0f}' for x in v)})" if v else f"{e} none" for e, v in d.items()), flush=True)

print("== reverse order: MASQUE as layer 2 behind another layer (Xray only)", flush=True)
json.dump({"log": {"loglevel": "warning", "access": "/tmp/cmp/up-access.log"}, "inbounds": [{"listen": "127.0.0.1", "port": UP, "protocol": "socks",
    "settings": {"auth": "password", "accounts": [{"user": "u", "pass": "p"}], "udp": True}}], "outbounds": [{"protocol": "freedom"}]}, open("up.json", "w"))
upcmd = [X, "run", "-c", "/tmp/cmp/up.json"]
for tr in ("h3", "h2"):
    layer1 = start(upcmd, "/tmp/cmp/up.log"); time.sleep(1); log = f"/tmp/cmp/rev-{tr}.log"
    p = start(command("xray", tr, up=True), log); first = wait_warp(30)
    via = "162.159.198" in open("/tmp/cmp/up-access.log").read()
    print(f"   {tr}: first request {s(first)}, went through layer 1: {via}", flush=True)
    if first is None: tail(log, 15)
    else:
        time.sleep(75); print(f"   {tr}: after 75 s idle: {s(wait_warp(60))}", flush=True)
        stop(layer1); time.sleep(3); layer1 = start(upcmd, "/tmp/cmp/up.log")
        back = wait_warp(120); print(f"   {tr}: layer 1 restarted, back after: {s(back)}", flush=True)
        if back is None: tail(log, 10)
    stop(p); stop(layer1); open("/tmp/cmp/up-access.log", "w").close()
sys.exit(1 if bad else 0)
