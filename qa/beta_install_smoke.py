#!/usr/bin/env python3
"""Disposable public-feed AOSP smoke. No production writes, no keys, no adb upgrade."""
import argparse
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
import time
import urllib.request
import xml.etree.ElementTree as ET

REPO = "l610128078/yanhua"
APP = "cn.sky.bloom"
BASE_VERSION = "1.14.16"
BASE_CODE = 49
BASE_SHA = "b06b79f5ae36a9d1b128e09d9468e82c41acfc518e6acc30b83ea00bc3ee363c"
CERT_SHA = "45fcded3824d95601fb68d0b57ad899ed23a6bb9e95f6a7aeec04a6116543211"
BETA_NAME = "1.14.17-beta.2"
BETA_CODE = 50
PKG_INSTALLERS = {"com.android.packageinstaller", "com.google.android.packageinstaller"}
FEED_BASE = f"https://raw.githubusercontent.com/{REPO}/main/"
OUT = None
SERIAL = None
SH = None
COUNTER = 0

class GateError(RuntimeError):
    pass

def require(cond, why):
    if not cond:
        raise GateError(why)

def command(args, timeout=30, check=True):
    proc = subprocess.run([str(x) for x in args], timeout=timeout, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT)
    if check and proc.returncode:
        raise GateError(f"Command failed {args[0]} ({proc.returncode}): {proc.stdout.decode('utf-8','replace')[-1000:]}")
    return proc.stdout

def adb(*args, timeout=30, check=True):
    return command(["adb","-s",SERIAL,*args],timeout=timeout,check=check)

def shell(*args,timeout=30,check=True):
    return adb("shell",*args,timeout=timeout,check=check).decode("utf-8","replace")

def fetch(url, max_bytes):
    # Public, authenticated-by-HTTPS request; no token, proxy injection, or trust changes.
    request=urllib.request.Request(url,headers={"User-Agent":"SkyBloom-disposable-QA/1","Cache-Control":"no-cache"})
    with urllib.request.urlopen(request,timeout=25) as fd:
        data=fd.read(max_bytes+1)
    require(len(data)<=max_bytes, "Public response too large")
    return data

def properties(data):
    # The three ASCII values must be single lines. Notes may use Java escapes.
    lines=data.decode("utf-8").splitlines()
    result={}
    for k in ("versionName","versionCode","sha256","signature"):
        entries=[x[len(k)+1:] for x in lines if x.startswith(k+"=")]
        require(len(entries)==1 and entries[0],f"Invalid manifest {k}")
        result[k]=entries[0]
    return result

def validate_feed(name,code,sha,beta):
    file="update-beta.properties" if beta else "update.properties"
    props=properties(fetch(FEED_BASE+file,32768))
    require(props["versionName"]==name and props["versionCode"]==str(code)
            and props["sha256"]==sha, f"PUBLIC_FEED_HOLD: {file} mismatch {props['versionName']} code {props['versionCode']}")
    # Actual installed app performs cryptographic manifest verification; host checks agreement only.
    require(re.fullmatch(r"[A-Za-z0-9+/=]+",props["signature"]) is not None,"Missing signed feed")
    print(f"PUBLIC_FEED_MATCH {file} {name} code {code} sha256 {sha}",flush=True)

def external_apk(version,code,sha,pre,aapt,apksigner):
    # Exact public release metadata independently read via authorized GitHub connector.
    # This avoids duplicating unauthenticated metadata API requests on a shared CI IP.
    # The real APK download remains the normal fixed public URL; no API retry or proxy.
    pinned={
        "1.14.16": ("v1.14.16",False,5453845,BASE_SHA,"https://github.com/l610128078/yanhua/releases/download/v1.14.16/SkyBloom-1.14.16.apk"),
        "1.14.17-beta.2": ("v1.14.17-beta.2",True,5462037,"d98f5d9ec16994d2adf9f15582e1595eead7e610742f3ab04907ce8df5c13be0","https://github.com/l610128078/yanhua/releases/download/v1.14.17-beta.2/SkyBloom-1.14.17-beta.2.apk"),
    }
    # Public release asset IDs 959004799 / 959177929; non-draft tags checked.
    require(version in pinned,"Release not in independently verified metadata")
    tag,prerelease,size,pinned_sha,download=pinned[version]
    require(tag=="v"+version and prerelease==pre and pinned_sha==sha,
            "Release tagging/channel/digest mismatch")
    file=f"SkyBloom-{version}.apk"
    require(download==f"https://github.com/{REPO}/releases/download/{tag}/{file}","APK URL mismatch")
    require(0<size<100_000_000,"APK asset size out of bounds")
    path=OUT/file
    data=fetch(download,size)
    require(hashlib.sha256(data).hexdigest()==sha and len(data)==size,"APK asset hash/size mismatch")
    path.write_bytes(data)
    badging=command([aapt,"dump","badging",path]).decode("utf-8","replace")
    expected=f"package: name='{APP}' versionCode='{code}' versionName='{version}'"
    require(expected in badging,f"APK package/version mismatch ({version})")
    verified=command([apksigner,"verify","--print-certs",path]).decode("utf-8","replace")
    digests=re.findall(r"(?im)^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-f]{64})\s*$",verified)
    require([x.lower() for x in digests]==[CERT_SHA],"Original certificate mismatch")
    print(f"APK_EXTERNAL_VERIFIED {version} code {code} cert {CERT_SHA} sha256 {sha}",flush=True)
    return path

def screenshot(name):
    try:
        (OUT/(name+".png")).write_bytes(adb("exec-out","screencap","-p"))
    except Exception as e:
        print("Screenshot failed:",e,flush=True)

def dump():
    global COUNTER
    last=None
    for _ in range(3):
        try:
            shell("uiautomator","dump","--compressed","/sdcard/skybloom-smoke-window.xml",timeout=20)
            payload=adb("exec-out","cat","/sdcard/skybloom-smoke-window.xml")
            root=ET.fromstring(payload)
            COUNTER+=1
            (OUT/f"ui-{COUNTER:03d}.xml").write_bytes(payload)
            return list(root.iter("node"))
        except (GateError, ET.ParseError, subprocess.TimeoutExpired) as e:
            last=e; time.sleep(1)
    raise GateError(f"Unable to read UI hierarchy: {last}")

def pred(text, package=APP, prefix=False, resource=False):
    def matches(n):
        if package is not None and n.get("package") not in ({package} if isinstance(package,str) else package):
            return False
        fields=[n.get("resource-id","")] if resource else [n.get("text",""),n.get("content-desc","")]
        return any(v.startswith(text) if prefix else v==text for v in fields)
    return matches

def wait_node(match, label, timeout=30, scroll=False):
    deadline=time.monotonic()+timeout
    scroll_step=0
    while time.monotonic()<deadline:
        nodes=dump()
        for n in nodes:
            if match(n): return n
        if scroll:
            # Scroll the visible settings list, not a blind tap.
            candidates=[n for n in nodes if n.get("scrollable")=="true" and n.get("package")==APP]
            if candidates:
                x1,y1,x2,y2=bounds(candidates[-1]); x=(x1+x2)//2
                high=y1+(y2-y1)//5; low=y1+(y2-y1)*4//5
                y_from,y_to=(low,high) if scroll_step%8<4 else (high,low)
                shell("input","swipe",str(x),str(y_from),str(x),str(y_to),"420")
                scroll_step+=1
        time.sleep(.8)
    raise GateError(f"UI timeout: {label}")

def bounds(n):
    xs=list(map(int,re.findall(r"\d+",n.get("bounds",""))))
    require(len(xs)==4 and xs[2]>xs[0] and xs[3]>xs[1],"Target bounds unavailable")
    return xs

def tap(n):
    require(n.get("enabled")!="false","Target disabled")
    x1,y1,x2,y2=bounds(n)
    shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
    time.sleep(.65)

def click(text,package=APP,prefix=False,timeout=30,scroll=False):
    tap(wait_node(pred(text,package,prefix),text,timeout,scroll))

def state_switch(text,checked,set_value=False):
    n=wait_node(pred(text),text,30,True)
    require(n.get("checkable")=="true","Expected app setting switch")
    if n.get("checked")!=str(checked).lower():
        require(set_value,f"Preference changed unexpectedly: {text}")
        tap(n)
    n=wait_node(lambda q:pred(text)(q) and q.get("checked")==str(checked).lower(),text+" correct state",10)
    require(n.get("checkable")=="true","Switch state unavailable")
    print(f"PREFERENCE {text}={checked}",flush=True)

def installed():
    payload=shell("dumpsys","package",APP)
    codes=re.findall(r"\bversionCode=(\d+)\b",payload)
    names=re.findall(r"\bversionName=([^\s]+)",payload)
    return (int(codes[0]),names[0]) if codes and names else (0,"")

def resumed():
    payload=shell("dumpsys","activity","activities")
    for line in payload.splitlines():
        if "mResumedActivity" in line or "topResumedActivity" in line:
            m=re.search(r"(?:u\d+ )([\w.]+)/([\w.$]+)",line)
            if m:return m.group(1)+"/"+m.group(2)
    return ""

def options(version):
    shell("am","start","-W","-n",APP+"/.Options")
    click("关于与更新",prefix=True,scroll=True)
    require(installed()[1]==version,"Unexpected installed version in About")

def request_download():
    click("检查更新　 当前 v"+BASE_VERSION,prefix=True,scroll=True)
    n=wait_node(pred("发现测试版 v"+BETA_NAME),"exact signed beta update dialog",55)
    screenshot("signed-beta-dialog")
    click("直接下载")
    wait_node(pred("下载完成，已通过安全校验"),"verified downloaded APK",250)
    screenshot("download-verified")
    click("安装")

def unknown_source():
    # First download may require actual Android Settings approval on this fresh emulator.
    def permission_dialog(n): return pred("允许安装应用更新")(n)
    n=wait_node(lambda n:permission_dialog(n) or n.get("package") in PKG_INSTALLERS,
                "allow install permission or native package installer",25)
    if n.get("package") in PKG_INSTALLERS:
        return
    screenshot("unknown-source-app-dialog")
    click("前往设置")
    wait_node(lambda n:n.get("package")=="com.android.settings","native settings",20)
    require(resumed().split("/")[0]=="com.android.settings","Expected Android Settings activity")
    wait_node(pred("天幕烟花","com.android.settings",prefix=True),"unknown-source permission app identity",20)
    switch=wait_node(lambda n:n.get("package")=="com.android.settings" and n.get("checkable")=="true" and
                     ("switch" in n.get("resource-id","").lower() or "switch" in n.get("class","").lower()),
                     "native unknown sources switch",20)
    screenshot("android-unknown-source")
    if switch.get("checked")!="true":tap(switch)
    wait_node(lambda n:n.get("package")=="com.android.settings" and n.get("checkable")=="true" and
              n.get("checked")=="true","native permission enabled",15)
    shell("input","keyevent","BACK")
    wait_node(pred("检查更新　 当前 v"+BASE_VERSION,prefix=True),"return to app settings",25,True)
    request_download()

def native_install():
    # Explicitly require native package installer package and app name before confirmation.
    wait_node(lambda n:n.get("package") in PKG_INSTALLERS,"native system package installer",35)
    wait_node(pred("天幕烟花",PKG_INSTALLERS,prefix=True),"installer app identity",25)
    screenshot("native-installer-before-confirm")
    native=resumed()
    require(native.split("/")[0] in PKG_INSTALLERS,"Activity isn't system package installer")
    require(installed()==(BASE_CODE,BASE_VERSION),"Unexpected package version before native install")
    install_node=wait_node(lambda n:n.get("package") in PKG_INSTALLERS and (
        n.get("text","").casefold() in {"install","安装","update","更新"} or
        n.get("resource-id","").endswith((":id/install_button",":id/ok_button"))
    ),"system installer install/update button",35)
    print(f"NATIVE_INSTALL_CONFIRMED_UI {native}",flush=True)
    tap(install_node)
    deadline=time.monotonic()+120
    while time.monotonic()<deadline:
        if installed()==(BETA_CODE,BETA_NAME):break
        nodes=dump()
        forbidden=("problem parsing","not installed","解析软件包","应用未安装","安装失败","can't install")
        require(not any(any(term in n.get("text","").casefold() for term in forbidden) for n in nodes
                        if n.get("package") in PKG_INSTALLERS),"Native package installer rejected APK")
        time.sleep(1)
    require(installed()==(BETA_CODE,BETA_NAME),"Native installer did not complete exact beta upgrade")
    screenshot("after-native-install")
    print(f"NATIVE_INSTALL_UPGRADE_PASS {BASE_CODE}->{BETA_CODE}",flush=True)
    # AOSP retains InstallSuccess in front of even an explicit app launch.
    # The first exact smoke proved the version upgrade but showed this real
    # modal still foreground in ui-049.xml / failure-activity.txt. Dismiss
    # the genuine native success dialog as a user would, before app checks.
    success=wait_node(lambda n:n.get("package") in PKG_INSTALLERS and (
        n.get("resource-id","").endswith(":id/install_success") or
        n.get("text","").casefold() in {"app installed.","应用已安装","已安装应用"}
    ),"native installer success UI",30)
    require(success.get("package") in PKG_INSTALLERS,"Native install success not verified")
    screenshot("native-install-success")
    done=wait_node(lambda n:n.get("package") in PKG_INSTALLERS and
        n.get("text","").casefold() in {"done","完成"} and n.get("clickable")=="true",
        "native success Done button",20)
    tap(done)
    deadline=time.monotonic()+20
    while time.monotonic()<deadline and resumed().split("/")[0] in PKG_INSTALLERS:
        time.sleep(.5)
    require(resumed().split("/")[0] not in PKG_INSTALLERS,"Native installer did not dismiss")
    require(installed()==(BETA_CODE,BETA_NAME),"Version changed after Done")
    print("NATIVE_INSTALL_SUCCESS_DISMISSED",flush=True)

def verify_fpv():
    shell("am","start","-W","-n",APP+"/.Main")
    # Camera is app-functional permission, not unknown-source installation permission.
    # Grant via UI only when requested. A first-run demo may have to stop.
    deadline=time.monotonic()+75
    while time.monotonic()<deadline:
        nodes=dump()
        for n in nodes:
            if n.get("package") in {"com.android.permissioncontroller","com.google.android.permissioncontroller"} and (
                n.get("text","").casefold() in {"while using the app","while using this app","仅在使用应用时允许","使用应用时"} or
                n.get("resource-id","").endswith(":id/permission_allow_foreground_only_button")):
                tap(n);break
            if pred("停止")(n) and n.get("enabled")!="false":
                tap(n);break
            if pred("穿越机")(n) and n.get("enabled")!="false":
                tap(n);time.sleep(2)
                if resumed().endswith(("/.FlightActivity","/cn.sky.bloom.FlightActivity")):
                    wait_node(pred("退出"),"FPV actual screen exit control",20)
                    screenshot("fpv-entry")
                    print("FPV_ENTRY_PASS via main UI",flush=True)
                    return
                break
        time.sleep(1)
    raise GateError("FPV actual UI entry failed")

def run(args):
    global OUT,SERIAL
    OUT=pathlib.Path(args.out).resolve();OUT.mkdir(parents=True,exist_ok=True)
    require(re.fullmatch(r"[a-f0-9]{64}",args.beta_sha) is not None,"Expected exact lowercase beta APK SHA256")
    # Feed must already be separately authorized/enabled publicly; this script never writes it.
    validate_feed(BASE_VERSION,BASE_CODE,BASE_SHA,False)
    validate_feed(BETA_NAME,BETA_CODE,args.beta_sha,True)
    baseline=external_apk(BASE_VERSION,BASE_CODE,BASE_SHA,False,args.aapt2,args.apksigner)
    external_apk(BETA_NAME,BETA_CODE,args.beta_sha,True,args.aapt2,args.apksigner)
    if args.prepare_only:
        print("PREFLIGHT_ONLY_PASS – no installer/UI evidence",flush=True);return
    require(args.confirm_disposable and re.fullmatch(r"emulator-\d+",args.serial or ""),
            "Supply an explicit disposable emulator serial and --confirm-disposable")
    SERIAL=args.serial
    require(shell("getprop","ro.kernel.qemu").strip()=="1" or shell("getprop","ro.boot.qemu").strip()=="1",
            "Refusing non-emulator Android device")
    require(shell("getprop","ro.build.version.sdk").strip()=="30","Expected AOSP API30")
    require(installed()==(0,"") and not shell("pm","path",APP,check=False).strip().startswith("package:"),
            "Refusing preexisting SkyBloom install; use new AVD")
    # The sole adb install in this script: baseline installation on an empty disposable emulator.
    result=adb("install",baseline,timeout=90).decode("utf-8","replace")
    require("Success" in result and installed()==(BASE_CODE,BASE_VERSION),"Baseline install failed")
    print("BASELINE_INSTALLED code49",flush=True)
    options(BASE_VERSION)
    state_switch("启动时自动检查更新",True)
    state_switch("接收测试版更新",False)
    # Seed independent preference and update opt-in using actual UI.
    state_switch("启动时自动检查更新",False,True)
    state_switch("接收测试版更新",True,True)
    shell("am","force-stop",APP)
    options(BASE_VERSION)
    state_switch("启动时自动检查更新",False)
    state_switch("接收测试版更新",True)
    # Read public feeds again immediately before engaging installed app.
    validate_feed(BASE_VERSION,BASE_CODE,BASE_SHA,False)
    validate_feed(BETA_NAME,BETA_CODE,args.beta_sha,True)
    request_download()
    unknown_source()
    native_install()
    options(BETA_NAME)
    state_switch("启动时自动检查更新",False)
    state_switch("接收测试版更新",True)
    verify_fpv()
    print("SKYBLOOM_SIGNED_BETA_NATIVE_INSTALL_SMOKE_PASS code49->50; original signer and exact asset hashes; real download/security dialog; native package installer; preferences retained; FPV entry",flush=True)

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--beta-sha",required=True,help="Independently gated public beta.2 original-signed APK SHA256")
    parser.add_argument("--serial")
    parser.add_argument("--confirm-disposable",action="store_true")
    parser.add_argument("--prepare-only",action="store_true")
    parser.add_argument("--out",default="out/beta-install-smoke")
    parser.add_argument("--aapt2",default="aapt2")
    parser.add_argument("--apksigner",default="apksigner")
    try:
        run(parser.parse_args())
    except (GateError, OSError, ValueError, subprocess.SubprocessError) as e:
        print("SKYBLOOM_SIGNED_BETA_NATIVE_INSTALL_SMOKE_HOLD",str(e),file=sys.stderr,flush=True)
        if SERIAL:
            screenshot("failure")
            try:(OUT/"failure-activity.txt").write_text(shell("dumpsys","activity","activities"),encoding="utf-8")
            except Exception:pass
        sys.exit(1)
