"""Trames CI: one HTTP/3 request over QUIC to 127.0.0.1:<port> (a UDP relay),
with the TLS name <host> and QUIC packets of <size> bytes.
usage: quic_check.py <port> <host> <size>"""
import asyncio, sys
from aioquic.asyncio import connect
from aioquic.asyncio.protocol import QuicConnectionProtocol
from aioquic.h3.connection import H3_ALPN, H3Connection
from aioquic.h3.events import DataReceived, HeadersReceived
from aioquic.quic.configuration import QuicConfiguration


class Client(QuicConnectionProtocol):
    def __init__(self, *a, **k):
        super().__init__(*a, **k)
        self.h3 = H3Connection(self._quic)
        self.done = asyncio.get_event_loop().create_future()
        self.status, self.body = b"?", b""

    def quic_event_received(self, event):
        for e in self.h3.handle_event(event):
            if isinstance(e, HeadersReceived):
                self.status = dict(e.headers).get(b":status", b"?")
            elif isinstance(e, DataReceived):
                self.body += e.data
            if getattr(e, "stream_ended", False) and not self.done.done():
                self.done.set_result(True)


async def main(port, host, size):
    cfg = QuicConfiguration(is_client=True, alpn_protocols=H3_ALPN, server_name=host, max_datagram_size=size)
    async with connect("127.0.0.1", port, configuration=cfg, create_protocol=Client) as c:
        sid = c._quic.get_next_available_stream_id()
        c.h3.send_headers(sid, [(b":method", b"GET"), (b":scheme", b"https"), (b":authority", host.encode()),
                                (b":path", b"/cdn-cgi/trace"), (b"user-agent", b"trames-ci")], end_stream=True)
        c.transmit()
        await asyncio.wait_for(c.done, 15)
        body = c.body.decode(errors="replace")
        print("HTTP/3 %s, packets %d B: %s" % (c.status.decode(), size,
              " ".join(l for l in body.splitlines() if l.split("=")[0] in ("ip", "colo", "warp", "http"))))
        return "warp=on" in body or "warp=plus" in body


ok = asyncio.run(asyncio.wait_for(main(int(sys.argv[1]), sys.argv[2], int(sys.argv[3])), 30))
sys.exit(0 if ok else 1)
