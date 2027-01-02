import zipfile,re,subprocess,os,shutil,plistlib,struct,glob
from PIL import Image,ImageDraw
def sh(*a): subprocess.run(a,check=True)
z=zipfile.ZipFile('/tmp/nand.zip')
with open('/tmp/orig.img','wb') as o:
    o.truncate(128000*4096)
    for n in z.namelist():
        m=re.match(r'nand/cs(\d)/(\d+)\.page',n)
        if not m: continue
        lba=(int(m[2])-256)*4+int(m[1])-3
        if 0<=lba<128000: o.seek(lba*4096); o.write(z.read(n)[:4096])
shutil.copy('/tmp/orig.img','/tmp/new.img')
os.makedirs('/tmp/mnt',exist_ok=True)
r=subprocess.run(['mount','-t','hfsplus','-o','loop,force,rw','/tmp/new.img','/tmp/mnt'])
if r.returncode:
    h=open('/tmp/orig.img','rb').read(1600)[1024:1100]; print('DIAG head',h.hex())
    for x in subprocess.run(['dmesg'],capture_output=True,text=True).stdout.split('\n')[-6:]: print('DIAG',x)
    raise SystemExit(1)
try:
    apps='/tmp/mnt/Applications'; print(sorted(os.listdir(apps)))
    dst=apps+'/PodStore.app'; sh('cp','-a',apps+'/Calculator.app',dst)
    p=dst+'/Info.plist'; raw=open(p,'rb').read(); d=plistlib.loads(raw)
    print({k:d[k] for k in d if 'Bundle' in k or 'Icon' in k or 'SB' in k})
    d.update(CFBundleIdentifier='qos.podstore',CFBundleDisplayName='iPod Store',CFBundleName='iPod Store',CFBundleIconFile='podstore.png')
    open(p,'wb').write(plistlib.dumps(d,fmt=plistlib.FMT_BINARY if raw[:6]==b'bplist' else plistlib.FMT_XML))
    for f in glob.glob(dst+'/*.lproj/InfoPlist.strings'): os.remove(f)
    if os.path.exists('ipodstore.png'): im=Image.open('ipodstore.png').convert('RGB')
    else:
        im=Image.new('RGB',(570,570)); g=ImageDraw.Draw(im)
        for y in range(570): g.line((0,y,570,y),fill=(170-y//4,215-y//4,255-y//4))
        g.arc((205,90,365,390),180,360,fill=(40,40,45),width=22)
        g.polygon([(125,230),(445,230),(465,480),(105,480)],fill=(240,242,246))
        g.polygon([(355,300),(376,355),(435,358),(389,395),(405,452),(355,420),(305,452),(321,395),(275,358),(334,355)],fill=(25,25,30))
    im.resize((57,57),Image.LANCZOS).save(dst+'/podstore.png')
    for c in glob.glob('/tmp/mnt/**/com.apple.mobile.installation.plist',recursive=True): print('cache',c); os.remove(c)
finally:
    sh('sync'); sh('umount','/tmp/mnt')
n=0
with open('/tmp/orig.img','rb') as a,open('/tmp/new.img','rb') as b,open('app/src/main/assets/patch.bin','wb') as o:
    for i in range(128000):
        x,y=a.read(4096),b.read(4096)
        if x!=y: o.write(struct.pack('>I',i)+y); n+=1
print('changed blocks',n); assert 0<n<5000
