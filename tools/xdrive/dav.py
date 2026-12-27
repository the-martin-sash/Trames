"""Trames CI: a WebDAV storage in memory that answers like Yandex Disk (PUT, GET, DELETE,
PROPFIND with <d:href>, Basic login:pass). usage: dav.py <port>; GET /__stat counts the requests."""
import http.server,base64,threading,sys,re
F={};L=threading.Lock();N={}
A="Basic "+base64.b64encode(b"login:pass").decode()
class H(http.server.BaseHTTPRequestHandler):
    protocol_version="HTTP/1.1"
    def log_message(s,*a):pass
    def r(s,c,b=b"",h={}):
        N[(s.command,c)]=N.get((s.command,c),0)+1
        s.send_response(c)
        for k,v in h.items(): s.send_header(k,v)
        s.send_header("Content-Length",str(len(b)));s.end_headers();s.wfile.write(b)
    def do(s):
        n=int(s.headers.get("Content-Length") or 0)
        if "chunked" in (s.headers.get("Transfer-Encoding")or""):
            b=b""
            while True:
                k=int(s.rfile.readline().split(b";")[0],16);d=s.rfile.read(k);s.rfile.readline();b+=d
                if not k:break
        else: b=s.rfile.read(n)
        if s.path=="/__stat": return s.r(200,repr((sorted(N.items()),len(F))).encode())
        if s.headers.get("Authorization")!=A: return s.r(401)
        p=s.path.split("?")[0]
        with L:
            if s.command=="PUT":
                F[p]=b; return s.r(201)
            if s.command=="DELETE": return s.r(204 if F.pop(p,None) is not None else 404)
            if s.command=="PROPFIND":
                x="".join(f"<d:response><d:href>{k}</d:href></d:response>" for k in [p]+sorted(F))
                return s.r(207,('<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">'+x+"</d:multistatus>").encode(),{"Content-Type":"application/xml"})
            d=F.get(p)
        if d is None: return s.r(404)
        m=re.match(r"bytes=(\d+)-(\d*)",s.headers.get("Range")or"")
        if m:
            a=int(m[1]);e=int(m[2]) if m[2] else len(d)-1
            if a>=len(d): return s.r(416)
            e=min(e,len(d)-1)
            return s.r(206,d[a:e+1],{"Content-Range":f"bytes {a}-{e}/{len(d)}"})
        s.r(200,d)
    do_GET=do_PUT=do_DELETE=do_PROPFIND=do
http.server.ThreadingHTTPServer(("127.0.0.1",int(sys.argv[1])),H).serve_forever()
