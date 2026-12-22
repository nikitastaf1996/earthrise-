import base64,json,os,subprocess,sys
for f in sys.argv[1:]:
    if not os.path.exists(f): continue
    b=json.dumps({"encoding":"base64","content":base64.b64encode(open(f,"rb").read()).decode()})
    r=subprocess.run(["gh","api",f"repos/{os.environ['GITHUB_REPOSITORY']}/git/blobs","--input","-","--jq",".sha"],input=b,capture_output=True,text=True)
    print(f"::notice title=blob::{os.path.basename(f)} {r.stdout.strip()}{r.stderr.strip()}")
