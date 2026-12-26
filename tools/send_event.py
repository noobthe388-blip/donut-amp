#!/usr/bin/env python3
"""Send one event to the running mod. Sends a TEST unless you pass --real.

    python3 send_event.py /path/to/.minecraft/config/donutamp.json Steve 25
"""
import argparse, json, sys, urllib.error, urllib.request

p = argparse.ArgumentParser()
p.add_argument('config'); p.add_argument('username'); p.add_argument('amount')
p.add_argument('--currency', default='GBP')
p.add_argument('--id', help='payment id, so a retry is not shown twice')
p.add_argument('--real', action='store_true', help='only for money that was actually received')
a = p.parse_args()

with open(a.config, encoding='utf-8') as f:
    cfg = json.load(f)
event = {'username': a.username, 'amount': a.amount, 'currency': a.currency, 'test': not a.real}
if a.id:
    event['id'] = a.id
req = urllib.request.Request(f"http://127.0.0.1:{cfg['webhookPort']}/donation", json.dumps(event).encode(),
                             {'Content-Type': 'application/json', 'X-DonutAMP-Token': cfg['webhookToken']})
opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
try:
    with opener.open(req, timeout=5) as r:
        print(r.read().decode().strip())
except urllib.error.HTTPError as e:
    sys.exit(f'Rejected ({e.code}): {e.read().decode().strip()}')
except OSError as e:
    sys.exit(f'Could not reach the mod. Is Minecraft running? {e}')
