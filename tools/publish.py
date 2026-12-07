"""Release this project using the existing Git Credential Manager login. Never print credentials."""
import json
import os
import subprocess
import sys
import urllib.request
import urllib.error
import base64
import hashlib
import urllib.parse
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SLUG = 'highway-rush-android'
ENV = dict(os.environ, GIT_TERMINAL_PROMPT='0', GCM_INTERACTIVE='never')

def git(*args):
    return subprocess.run(['git', '-c', f'safe.directory={ROOT.as_posix()}', '-C', str(ROOT), *args], check=True, text=True, capture_output=True, env=ENV).stdout.strip()

def credential():
    result = subprocess.run(['git', 'credential', 'fill'], input='protocol=https\nhost=github.com\n\n', text=True, capture_output=True, env=ENV, timeout=30)
    values = dict(line.split('=', 1) for line in result.stdout.splitlines() if '=' in line)
    if result.returncode or 'password' not in values:
        raise RuntimeError('Existing GitHub credential unavailable in this account.')
    return values['password']

TOKEN = credential()
def api(path, data=None, method=None, binary=False):
    url = path if path.startswith('https://') else 'https://api.github.com' + path
    body = data if binary else None if data is None else json.dumps(data).encode()
    # Use the Windows TLS certificate chain engine, including its intermediate retrieval.
    payload = {'url': url, 'token': TOKEN, 'method': method or ('POST' if body is not None else 'GET'), 'body': base64.b64encode(body).decode() if body is not None else None, 'contentType': 'application/octet-stream' if binary else 'application/json'}
    command = r'''$ErrorActionPreference='Stop'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; $p=[Console]::In.ReadToEnd() | ConvertFrom-Json; $headers=@{Authorization=('Bearer '+$p.token);Accept='application/vnd.github+json';'X-GitHub-Api-Version'='2022-11-28'}; try { $args=@{Uri=$p.url;Method=$p.method;Headers=$headers;ContentType=$p.contentType;UseBasicParsing=$true;TimeoutSec=120}; if ($null -ne $p.body) {$args.Body=[Convert]::FromBase64String($p.body)}; $r=Invoke-WebRequest @args; [Console]::Write($r.Content) } catch { if ($_.Exception.Response) {[Console]::Error.Write([int]$_.Exception.Response.StatusCode)} else {[Console]::Error.Write($_.Exception.Message)}; exit 1 }'''
    result = subprocess.run(['powershell', '-NoProfile', '-Command', command], input=json.dumps(payload), capture_output=True, text=True, encoding='utf-8', timeout=150)
    if result.returncode:
        if result.stderr.strip().isdigit():
            raise urllib.error.HTTPError(url, int(result.stderr.strip()), 'GitHub HTTP error', {}, None)
        raise RuntimeError(result.stderr.strip())
    return json.loads(result.stdout)

OWNER='MaksimDenisov31'
REPO='/repos/'+OWNER+'/'+SLUG
assert api('/user')['login'].lower()==OWNER.lower(), 'Unexpected GitHub account'
if '--check' in sys.argv:
    print('GitHub authentication verified:',OWNER)
    sys.exit()
try:
    repo=api(REPO)
    assert (ROOT/'.git').exists(), 'Repository name already in use; no matching local history'
except urllib.error.HTTPError as error:
    if error.code!=404:raise
    repo=api('/user/repos',{'name':SLUG,'description':'Native offline Android endless driving game. Two buttons, three lanes, obstacles and distance records.','private':False,'auto_init':False})
assert not repo['private'] and repo['permissions']['push']
if '--init' in sys.argv:
    if not (ROOT/'.git').exists():
        git('init','-b','main')
        git('config','user.name',OWNER)
        git('config','user.email',OWNER+'@users.noreply.github.com')
        git('remote','add','origin',repo['clone_url'])
    print('Public repository:',repo['html_url'])
    sys.exit()
assert '--release' in sys.argv, 'Use --check, --init or --release'
version=ET.parse(ROOT/'app/src/main/AndroidManifest.xml').getroot().get('{http://schemas.android.com/apk/res/android}versionName')
tag='v'+version
assert not git('status','--porcelain'), 'Commit reviewed source before publishing'
git('push','-u','origin','main')
if not git('tag','--list',tag):git('tag',tag)
assert git('rev-parse',tag)==git('rev-parse','HEAD'), 'Release tag points to another commit'
git('push','origin',tag)
try:release=api(REPO+'/releases/tags/'+tag)
except urllib.error.HTTPError as error:
    if error.code!=404:raise
    release=api(REPO+'/releases',{'tag_name':tag,'target_commitish':git('rev-parse','HEAD'),'name':'Highway Rush — Android '+version,'body':(ROOT/'docs/release-notes.md').read_text(encoding='utf-8'),'draft':False,'prerelease':False})
existing={a['name'] for a in api(REPO+'/releases/'+str(release['id'])+'/assets')}
for name in ['HighwayRush-Android-'+version+'.apk','SHA256SUMS.txt']:
    if name not in existing:
        api(release['upload_url'].split('{')[0]+'?name='+urllib.parse.quote(name),(ROOT/'dist'/name).read_bytes(),binary=True)
    print('Published:',name)
release=api(REPO+'/releases/tags/'+tag)
for asset in release['assets']:
    target=ROOT/'.tools'/('verified-'+asset['name'])
    command="[Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; $p=[Console]::In.ReadToEnd()|ConvertFrom-Json; Invoke-WebRequest -UseBasicParsing -Uri $p.url -OutFile $p.target -ErrorAction Stop"
    subprocess.run(['powershell','-NoProfile','-Command',command],input=json.dumps({'url':asset['browser_download_url'],'target':str(target)}),text=True,capture_output=True,check=True,timeout=120)
    assert hashlib.sha256(target.read_bytes()).digest()==hashlib.sha256((ROOT/'dist'/asset['name']).read_bytes()).digest()
    print('PASS public download SHA256:',asset['name'])
assert git('rev-parse','HEAD') in git('ls-remote','origin','refs/heads/main')
print('Release:',release['html_url'])
