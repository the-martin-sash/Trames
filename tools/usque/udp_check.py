"""Trames CI: one DNS query over SOCKS5 UDP ASSOCIATE (RFC 1928 §7), the way
hev-socks5-tunnel relays apps' UDP in standard mode.
usage: udp_check.py <socks_port> <user> <pass>"""
import socket, struct, sys, os
port, user, pw = int(sys.argv[1]), sys.argv[2].encode(), sys.argv[3].encode()
c = socket.create_connection(("127.0.0.1", port), timeout=10)
c.sendall(b"\x05\x01\x02"); assert c.recv(2) == b"\x05\x02"
c.sendall(b"\x01" + bytes([len(user)]) + user + bytes([len(pw)]) + pw); assert c.recv(2)[1] == 0
c.sendall(b"\x05\x03\x00\x01" + b"\0" * 6)
r = c.recv(64); assert r[1] == 0, "UDP ASSOCIATE refused: %r" % r
if r[3] == 1:
    host, rport = socket.inet_ntoa(r[4:8]), struct.unpack(">H", r[8:10])[0]
else:
    raise SystemExit("unexpected address type %d" % r[3])
if host == "0.0.0.0": host = "127.0.0.1"
qid = os.urandom(2)
q = qid + b"\x01\x00\x00\x01\x00\x00\x00\x00\x00\x00" + b"\x03www\x0acloudflare\x03com\x00" + b"\x00\x01\x00\x01"
u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); u.settimeout(8)
u.sendto(b"\x00\x00\x00\x01" + socket.inet_aton("1.1.1.1") + struct.pack(">H", 53) + q, (host, rport))
d, _ = u.recvfrom(4096)
assert d[3] == 1 and d[10:12] == qid, "bad reply"
an = struct.unpack(">H", d[10 + 6:10 + 8])[0]
print("UDP OK: DNS answer with %d records via %s:%d" % (an, host, rport))
