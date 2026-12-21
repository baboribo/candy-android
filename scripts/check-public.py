"""Fail CI without printing credentials or reading untracked configuration."""
from pathlib import Path
import re, subprocess, sys
root = Path(__file__).resolve().parents[1]
paths = subprocess.check_output(['git','ls-files','-z'],cwd=root).decode().strip(chr(0)).split(chr(0))
bad = re.compile(r'(?i)(^|/)(keystore|supabase|admin|\.env[^/]*|local\.properties|google-services\.json|signing\.properties|keystore\.properties)(/|$)|\.(keystore|jks|pem|p12|pfx|key|apk|aab|hprof|log)$')
tokens = re.compile(rb'(?i)-----BEGIN (?:[A-Z ]+ )?PRIVATE KEY-----|sb_(?:secret|publishable)_[a-z0-9_-]{15,}|gh[pousr]_[a-z0-9]{32,}|github_pat_[a-z0-9_]{30,}|AKIA[A-Z0-9]{16}|AIza[\w-]{32}|eyJ[\w-]{15,}\.[\w-]{15,}\.[\w-]{12,}|sk-[a-z0-9_-]{28,}|https://[a-z0-9-]+\.supabase\.co|figma\.com/design/|(?:SAPISID|__Secure-3PSID)=[\w.-]{18,}')
errors = []
for path in paths:
    p=root/path
    if bad.search(path) or p.is_symlink() or tokens.search(p.read_bytes()):
        errors.append(path)
    if path.startswith('.github/workflows/') and b'secrets.' in p.read_bytes().lower():
        errors.append(path)
for original,copy in [('LICENSE','GPL-3.0'),('NOTICE.md','Candy'),('third_party/pretendard/LICENSE.txt','Pretendard'),('third_party/pretendard/LICENSE-JP.txt','Pretendard-JP'),('third_party/kawarp/LICENSE','kawarp'),('third_party/lucide/NOTICE','Lucide'),('third_party/MaterialKolor.txt','MaterialKolor'),('third_party/Apache-2.0.txt','Apache-2.0'),('third_party/ejs.txt','ejs')]:
    if (root/original).read_bytes() != (root/'designsystem/src/main/assets/licenses'/(copy+'.txt')).read_bytes():
        errors.append(original)
if errors:
    sys.exit('Review tracked paths: '+', '.join(errors))
print(f'Public source checks passed for {len(paths)} tracked files.')
