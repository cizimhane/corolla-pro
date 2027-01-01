"""Sanal cihaz denemesi icin sahte ELM327: TCP 35000'de dinler, 1.6 motorun rolanti degerlerini verir."""
import socketserver, time
Y = {'0100': '4100BE3FA813', '0120': '412080000001', '0140': '4140FED08500', '010C': '410C0C80', '010D': '410D38', '0110': '4110015E', '0105': '41057B', '0104': '410440',
     '0142': '41423714', '010F': '410F46', '0106': '410682', '0107': '410785', '03': '430201330420', 'ATRV': '14.1V', 'ATI': 'ELM327 v1.5'}
class K(socketserver.BaseRequestHandler):
    def handle(s):
        b = b''
        while True:
            v = s.request.recv(64)
            if not v: return
            b += v
            while b'\r' in b:
                k, b = b.split(b'\r', 1); k = k.decode().strip().upper(); time.sleep(.02)
                s.request.sendall(((('SEARCHING...\r' if k == '0100' else '') + Y.get(k, 'OK' if k.startswith('AT') else 'NO DATA')) + '\r\r>').encode())
socketserver.ThreadingTCPServer.allow_reuse_address = True
socketserver.ThreadingTCPServer(('0.0.0.0', 35000), K).serve_forever()
