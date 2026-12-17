import socket, secrets
def available_port():
    for _ in range(64):
        port=30000+secrets.randbelow(18000)
        with socket.socket() as tcp, socket.socket(type=socket.SOCK_DGRAM) as udp:
            try:
                tcp.bind(('',port))
                udp.bind(('',port))
                return str(port)
            except OSError:
                continue
    raise RuntimeError("No free TCP+UDP port")
