#!/usr/bin/env python3
"""Serve Basil for iPhone over a hotspot / tethering / Wi-Fi so an iPhone can install it, and sync it with Android.

    python3 serve.py            # plain http on port 8000 (quick look, no offline)
    python3 serve.py --https    # also https on 8443 with a local certificate (offline, camera, location)

Sync: the server also keeps one shared backup at /dav/basil-backup.json (a small WebDAV-style store with ETags).
Basil on Android syncs with it through Settings → WebDAV (address http://<this computer>:8000/dav/), and Basil on
iPhone through Settings → Sync. A copy of every replaced backup is kept in sync/history/ (the last 20).

Needs only Python 3 (and the openssl command for --https; macOS and Linux have it).
Put this file next to the "basil-iphone" folder (as in the zip) or pass --dir.
"""
import argparse, base64, functools, hashlib, http.server, json, os, platform, re, shutil, socket, ssl, subprocess, sys, threading, time

HERE = os.path.dirname(os.path.abspath(__file__))


def local_name():
    """This computer's Bonjour name (e.g. bantas-macbook.local): stays the same when the IP address changes."""
    name = ''
    if platform.system() == 'Darwin':
        try:
            name = subprocess.run(['scutil', '--get', 'LocalHostName'], capture_output=True, text=True).stdout.strip()
        except OSError:
            name = ''
    if not name:
        name = socket.gethostname().split('.')[0]
    name = re.sub(r'[^A-Za-z0-9-]', '-', name).strip('-').lower()
    return name + '.local' if name else ''


def lan_ips():
    ips = set()
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(('10.255.255.255', 1))
        ips.add(s.getsockname()[0])
        s.close()
    except OSError:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ips.add(info[4][0])
    except OSError:
        pass
    return sorted(ip for ip in ips if not ip.startswith('127.'))


SYNC_DIR = os.path.join(HERE, 'sync')
SYNC_LOCK = threading.Lock()
SYNC_NAME = re.compile(r'^basil(-[A-Za-z0-9._-]+)?\.json$')


def etag_of(data):
    return '"%s"' % hashlib.sha1(data).hexdigest()[:20]


class Handler(http.server.SimpleHTTPRequestHandler):
    sync_password = None
    extensions_map = dict(http.server.SimpleHTTPRequestHandler.extensions_map)
    extensions_map.update({'.webmanifest': 'application/manifest+json', '.js': 'text/javascript', '.json': 'application/json',
                           '.crt': 'application/x-x509-ca-cert', '.txt': 'text/plain; charset=utf-8'})

    def end_headers(self):
        # always fresh app files, so a reinstall picks up the new version
        self.send_header('Cache-Control', 'no-cache')
        super().end_headers()

    # ---------- /dav/: the shared backup (works with Basil's Android WebDAV sync and the iPhone sync) ----------
    def dav_file(self):
        p = self.path.split('?')[0]
        if not p.startswith('/dav/'):
            return None
        name = p[5:]
        if name == '':
            return ''
        return name if SYNC_NAME.match(name) else False

    def dav_auth(self):
        if not self.sync_password:
            return True
        h = self.headers.get('Authorization', '')
        if h.startswith('Basic '):
            try:
                if base64.b64decode(h[6:]).decode('utf-8').split(':', 1)[1] == self.sync_password:
                    return True
            except Exception:
                pass
        self.send_response(401)
        self.send_header('WWW-Authenticate', 'Basic realm="Basil sync"')
        self.send_header('Content-Length', '0')
        self.end_headers()
        return False

    def dav_reply(self, code, body=b'', etag=None, ctype='application/json'):
        self.send_response(code)
        if etag:
            self.send_header('ETag', etag)
        self.send_header('Content-Type', ctype)
        self.send_header('Content-Length', str(len(body)))
        self.end_headers()
        if body and self.command != 'HEAD':
            self.wfile.write(body)

    def dav(self):
        name = self.dav_file()
        if name is None:
            return False
        if not self.dav_auth():
            return True
        if name is False:
            self.dav_reply(404)
            return True
        if name == '':
            info = {'basil': True, 'files': sorted(f for f in os.listdir(SYNC_DIR) if SYNC_NAME.match(f)) if os.path.isdir(SYNC_DIR) else []}
            self.dav_reply(200, json.dumps(info).encode())
            return True
        path = os.path.join(SYNC_DIR, name)
        with SYNC_LOCK:
            cur = open(path, 'rb').read() if os.path.exists(path) else None
            tag = etag_of(cur) if cur is not None else None
            if self.command in ('GET', 'HEAD'):
                self.dav_reply(200, cur, tag) if cur is not None else self.dav_reply(404)
            elif self.command == 'PUT':
                im, inm = self.headers.get('If-Match'), self.headers.get('If-None-Match')
                if (im and (tag is None or im.replace('W/', '') != tag)) or (inm == '*' and cur is not None):
                    self.dav_reply(412, b'', tag)  # changed elsewhere since this device last saw it
                    return True
                n = int(self.headers.get('Content-Length', '0'))
                body = self.rfile.read(n) if n > 0 else b''
                try:
                    json.loads(body.decode('utf-8'))
                except ValueError:
                    self.dav_reply(400)
                    return True
                os.makedirs(SYNC_DIR, exist_ok=True)
                if cur is not None and name == 'basil-backup.json':
                    hist = os.path.join(SYNC_DIR, 'history')
                    os.makedirs(hist, exist_ok=True)
                    shutil.copy(path, os.path.join(hist, 'basil-backup-%s.json' % time.strftime('%Y%m%d-%H%M%S')))
                    for old in sorted(os.listdir(hist))[:-20]:
                        os.remove(os.path.join(hist, old))
                tmp = path + '.tmp'
                with open(tmp, 'wb') as f:
                    f.write(body)
                os.replace(tmp, path)
                self.dav_reply(201 if cur is None else 204, b'', etag_of(body))
            elif self.command == 'DELETE':
                if cur is not None:
                    os.remove(path)
                self.dav_reply(204 if cur is not None else 404)
            else:
                self.dav_reply(405)
        return True

    def do_GET(self):
        if not self.dav():
            super().do_GET()

    def do_HEAD(self):
        if not self.dav():
            super().do_HEAD()

    def do_PUT(self):
        if not self.dav():
            self.send_error(405)

    def do_DELETE(self):
        if not self.dav():
            self.send_error(405)

    def translate_path(self, path):
        if path.split('?')[0] in ('/basil-ca.crt',) and self.server.ca_file:
            return self.server.ca_file
        return super().translate_path(path)

    def log_message(self, fmt, *args):
        sys.stderr.write('  %s  %s\n' % (self.client_address[0], fmt % args))


def run(port, root, ctx=None, ca_file=None):
    srv = http.server.ThreadingHTTPServer(('0.0.0.0', port), functools.partial(Handler, directory=root))
    srv.ca_file = ca_file
    if ctx:
        srv.socket = ctx.wrap_socket(srv.socket, server_side=True)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv


def openssl(*args):
    subprocess.run(['openssl'] + list(args), check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def make_certs(folder, ips, names=()):
    """A local certificate authority (made once and kept) and a server certificate for this computer's addresses."""
    os.makedirs(folder, exist_ok=True)
    ca_key, ca_crt = os.path.join(folder, 'basil-ca.key'), os.path.join(folder, 'basil-ca.crt')
    if not os.path.exists(ca_crt):
        openssl('req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-keyout', ca_key, '-out', ca_crt, '-days', '3650', '-sha256',
                '-subj', '/CN=Basil local CA (%s)' % socket.gethostname()[:30],
                '-addext', 'basicConstraints=critical,CA:TRUE', '-addext', 'keyUsage=critical,keyCertSign,cRLSign')
    key, csr, crt, ext = (os.path.join(folder, n) for n in ('server.key', 'server.csr', 'server.crt', 'server.ext'))
    san = ','.join(['DNS:localhost'] + ['DNS:' + n for n in names if n] + ['IP:' + ip for ip in ips + ['127.0.0.1']])
    with open(ext, 'w') as f:
        # iOS requires: SAN, serverAuth, and at most 825 days validity
        f.write('basicConstraints=CA:FALSE\nkeyUsage=digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\nsubjectAltName=%s\n' % san)
    openssl('req', '-newkey', 'rsa:2048', '-nodes', '-keyout', key, '-out', csr, '-subj', '/CN=Basil')
    openssl('x509', '-req', '-in', csr, '-CA', ca_crt, '-CAkey', ca_key, '-CAcreateserial', '-out', crt, '-days', '800', '-sha256', '-extfile', ext)
    return ca_crt, crt, key


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--dir', default=os.path.join(HERE, 'basil-iphone'), help='the web app folder')
    ap.add_argument('--port', type=int, default=8000)
    ap.add_argument('--https', action='store_true', help='also serve https on --https-port with a local certificate')
    ap.add_argument('--https-port', type=int, default=8443)
    ap.add_argument('--sync-password', help='require this password for /dav/ (user name: anything)')
    a = ap.parse_args()
    Handler.sync_password = a.sync_password
    if not os.path.exists(os.path.join(a.dir, 'index.html')):
        sys.exit('Can\'t find the app at %s (use --dir)' % a.dir)
    ips = lan_ips() or ['127.0.0.1']
    name = local_name()
    ca_file = None
    if a.https:
        try:
            ca_file, crt, key = make_certs(os.path.join(HERE, '.basil-certs'), ips, [name])
        except (OSError, subprocess.CalledProcessError):
            sys.exit('Couldn\'t make the certificate: is the "openssl" command installed?')
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ctx.load_cert_chain(crt, key)
        run(a.https_port, a.dir, ctx)
    run(a.port, a.dir, None, ca_file)

    print('\n  🌿 Basil for iPhone is being served. Keep this window open while the iPhone installs it.\n')
    print('  Connect the iPhone to the same hotspot / Wi-Fi as this computer, then open Safari at:\n')
    hosts = ([name] if name else []) + ips
    if name:
        print('  Best: the name below stays the same when the IP address changes, so Basil keeps its data.')
        print('  If Safari can\'t open it, use one of the number addresses.\n')
    for ip in hosts:
        if a.https:
            print('     1. http://%s:%d/basil-ca.crt   (once: install the certificate)' % (ip, a.port))
            print('     2. https://%s:%d/              (open the app, then Share → Add to Home Screen)\n' % (ip, a.https_port))
        else:
            print('     http://%s:%d/\n' % (ip, a.port))
    print('  Sync with Basil on Android: Settings → WebDAV → address  http://%s:%d/dav/' % (ips[0], a.port))
    print('  (leave user and password empty%s). Basil on iPhone: Settings → Sync.\n' % ('' if not a.sync_password else ', password: the one you set'))
    if not a.https:
        print('  Plain http works for trying Basil, but iOS only keeps it working offline over https.')
        print('  Run with --https for the full install (see HOW-TO-INSTALL.md).\n')
    print('  Press Ctrl+C to stop.\n')
    try:
        threading.Event().wait()
    except KeyboardInterrupt:
        print('\n  Stopped.')


if __name__ == '__main__':
    main()
