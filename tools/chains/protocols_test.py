"""Trames CI: every Xray protocol / transport as a chain layer, from share links
through the app's own parser and config builder (LiveTest.kt "xray"):
  curl -> client Xray -> previous layer's SOCKS5 -> server Xray -> local site
Checks the first request, that UDP links are recognised (CoreLink.dialsUdp must
match what really reaches the previous layer) and recovery after the server and
the previous layer restart.
usage: protocols_test.py <xray> <driver.jar> [<newer xray>: configs only]"""
import base64, json, os, subprocess, sys, tempfile, time

X, JAR = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2])
NEXT = os.path.abspath(sys.argv[3]) if len(sys.argv) > 3 else None
W = tempfile.mkdtemp(); os.chdir(W)
U = "11111111-2222-4333-8444-555555555555"
UPPORT, SITE, TARGET = 21900, 18099, 18444
sh = lambda c: subprocess.check_output(c, shell=True, text=True)
sh("openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 2 -subj /CN=hy.test "
   "-addext subjectAltName=DNS:hy.test -keyout k.pem -out c.pem 2>/dev/null")
PIN = sh("openssl x509 -in c.pem -noout -fingerprint -sha256").strip().split("=")[1].replace(":", "").lower()
PRIV, PUB = [l.split(":", 1)[1].strip() for l in sh(f"{X} x25519").splitlines() if ":" in l][:2]
SK = "MTIzNDU2Nzg5MDEyMzQ1Ng=="

def tls(net, alpn=None, **extra):
    t = {"certificates": [{"certificateFile": W + "/c.pem", "keyFile": W + "/k.pem"}]}
    if alpn: t["alpn"] = [alpn]
    return {"network": net, "security": "tls", "tlsSettings": t, **extra}

Q = f"security=tls&sni=hy.test&pcs={PIN}"
vl = lambda q: lambda p: f"vless://{U}@127.0.0.1:{p}?encryption=none&{q}#t"
tr = lambda q: lambda p: f"trojan://pw@127.0.0.1:{p}?{q}#t"
def vmess(p):
    return "vmess://" + base64.b64encode(json.dumps({"v": "2", "ps": "t", "add": "127.0.0.1", "port": str(p), "id": U,
        "aid": "0", "scy": "auto", "net": "ws", "type": "none", "host": "", "path": "/w", "tls": ""}).encode()).decode()
ss = lambda p: "ss://" + base64.urlsafe_b64encode(f"2022-blake3-aes-128-gcm:{SK}".encode()).decode().rstrip("=") + f"@127.0.0.1:{p}#t"
reality = {"network": "tcp", "security": "reality", "realitySettings": {"target": f"127.0.0.1:{TARGET}",
           "serverNames": ["hy.test"], "privateKey": PRIV, "shortIds": ["ab"]}}
VL, VM = {"clients": [{"id": U}], "decryption": "none"}, {"clients": [{"id": U}]}
VISION = {"clients": [{"id": U, "flow": "xtls-rprx-vision"}], "decryption": "none"}
TR = {"clients": [{"password": "pw"}]}
SS = {"method": "2022-blake3-aes-128-gcm", "password": SK, "network": "tcp,udp"}
ws, xh = {"wsSettings": {"path": "/w"}}, {"xhttpSettings": {"path": "/x"}}
CASES = [  # name, server protocol, server settings, server stream, link, UDP
    ("VLESS TCP TLS", "vless", VL, tls("tcp"), vl(Q + "&type=tcp"), False),
    ("VLESS WS TLS", "vless", VL, tls("ws", **ws), vl(Q + "&type=ws&path=%2Fw"), False),
    ("VLESS HTTPUpgrade TLS", "vless", VL, tls("httpupgrade", httpupgradeSettings={"path": "/h"}), vl(Q + "&type=httpupgrade&path=%2Fh"), False),
    ("VLESS gRPC TLS", "vless", VL, tls("grpc", grpcSettings={"serviceName": "g"}), vl(Q + "&type=grpc&serviceName=g"), False),
    ("VLESS XHTTP HTTP/2", "vless", VL, tls("xhttp", "h2", **xh), vl(Q + "&type=xhttp&path=%2Fx&alpn=h2"), False),
    ("VLESS XHTTP HTTP/3", "vless", VL, tls("xhttp", "h3", **xh), vl(Q + "&type=xhttp&path=%2Fx&alpn=h3"), True),
    ("VLESS mKCP", "vless", VL, {"network": "kcp"}, vl("security=none&type=kcp"), True),
    ("VLESS REALITY Vision", "vless", VISION, reality, vl(f"security=reality&sni=hy.test&fp=chrome&pbk={PUB}&sid=ab&type=tcp&flow=xtls-rprx-vision"), False),
    ("VMess WS", "vmess", VM, {"network": "ws", **ws}, vmess, False),
    ("Trojan TCP TLS", "trojan", TR, tls("tcp"), tr(Q + "&type=tcp"), False),
    ("Trojan WS TLS", "trojan", TR, tls("ws", **ws), tr(Q + "&type=ws&path=%2Fw"), False),
    ("Shadowsocks 2022", "shadowsocks", SS, {"network": "tcp"}, ss, False),
]
free = {"protocol": "freedom", "settings": {"finalRules": [{"action": "allow", "ip": ["127.0.0.0/8"]}]}}
inb = [{"listen": "127.0.0.1", "port": 21000 + i, "protocol": c[1], "settings": c[2], "streamSettings": c[3]} for i, c in enumerate(CASES)]
inb.append({"listen": "127.0.0.1", "port": TARGET, "protocol": "trojan", "settings": TR, "streamSettings": tls("tcp", "h2")})
json.dump({"log": {"loglevel": "warning"}, "inbounds": inb, "outbounds": [free]}, open("server.json", "w"))
json.dump({"log": {"loglevel": "warning", "access": W + "/up-access.log"}, "inbounds": [{"listen": "127.0.0.1", "port": UPPORT,
    "protocol": "socks", "settings": {"auth": "password", "accounts": [{"user": "u", "pass": "p"}], "udp": True}}],
    "outbounds": [free]}, open("up.json", "w"))
os.mkdir("www"); open("www/blob", "wb").write(os.urandom(2000000))

def run(cfg): return subprocess.Popen([X, "run", "-c", cfg], stdout=open(cfg + ".log", "a"), stderr=subprocess.STDOUT)
def get(i, t=8):
    r = subprocess.run(["curl", "-s", "-m", str(t), "--noproxy", "", "--socks5-hostname", f"u:p@127.0.0.1:{22000+i}",
        f"http://127.0.0.1:{SITE}/blob", "-o", "/dev/null", "-w", "%{size_download}"], capture_output=True, text=True)
    return r.stdout == "2000000"
def recover(i, limit=70):
    t0 = time.time()
    while time.time() - t0 < limit:
        if get(i): return f"{time.time() - t0:.0f} s"
        time.sleep(1)
    return None

site = subprocess.Popen([sys.executable, "-m", "http.server", str(SITE), "--bind", "127.0.0.1", "-d", "www"],
                        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
server, up, clients, fails = run("server.json"), run("up.json"), [], 0
udp_flag = []
for i, c in enumerate(CASES):
    r = subprocess.run(["java", "-cp", JAR, "LiveTestKt", "xray", c[4](21000 + i), str(22000 + i), str(UPPORT)], capture_output=True, text=True)
    if r.returncode: sys.exit(f"{c[0]}: {r.stderr[-600:]}")
    udp_flag.append("dialsUdp=true" in r.stderr)
    open(f"c{i}.json", "w").write(r.stdout)
    clients.append(run(f"c{i}.json"))
time.sleep(2)
first = [get(i) for i in range(len(CASES))]
access = open("up-access.log").read()
via = ["udp" if f"udp:127.0.0.1:{21000+i}" in access else "tcp" if f"tcp:127.0.0.1:{21000+i}" in access else "-" for i in range(len(CASES))]
server.terminate(); server.wait(); time.sleep(2); server = run("server.json"); time.sleep(1)
after_server = [recover(i) for i in range(len(CASES))]
up.terminate(); up.wait(); time.sleep(2); up = run("up.json"); time.sleep(1)
after_up = [recover(i) for i in range(len(CASES))]
for i, c in enumerate(CASES):
    nxt = "-"
    if NEXT:
        r = subprocess.run([NEXT, "run", "-test", "-c", f"c{i}.json"], capture_output=True, text=True)
        nxt = "ok" if r.returncode == 0 else "REFUSED " + (r.stdout + r.stderr).strip().splitlines()[-1][-200:]
    ok = first[i] and after_server[i] and after_up[i] and udp_flag[i] == c[5] == (via[i] == "udp") and nxt in ("-", "ok")
    fails += not ok
    print(f"{'OK  ' if ok else 'FAIL'} {c[0]:22} first={first[i]} via={via[i]} dialsUdp={udp_flag[i]} "
          f"server restart={after_server[i]} previous layer restart={after_up[i]} next Xray={nxt}", flush=True)
    if not ok: print("     " + "\n     ".join(open(f"c{i}.json.log").read().splitlines()[-6:]))
for p in [server, up, site] + clients: p.terminate()
sys.exit(1 if fails else 0)
