"""sameclasses.py <classes before> <classes after>: every built class must be the same, apart from line numbers and the order of the constant pool."""
import sys,os,subprocess,concurrent.futures as cf,re,hashlib
a,b=sys.argv[1:3]; jp=os.path.join(os.environ['JAVAP_HOME'],'bin','javap') if 'JAVAP_HOME' in os.environ else 'javap'
def ls(r): return {os.path.relpath(os.path.join(d,f),r).replace('\\','/'):os.path.join(d,f) for d,_,fs in os.walk(r) for f in fs if f.endswith('.class')}
A,B=ls(a),ls(b); gone=sorted(set(A)-set(B)); new=sorted(set(B)-set(A)); ask=[]
for k in sorted(set(A)&set(B)):
    if open(A[k],'rb').read()!=open(B[k],'rb').read(): ask.append(k)
def text(ps):
    o=subprocess.run([jp,'-p','-c','-v']+ps,capture_output=True).stdout.decode('utf8','replace').replace('\r\n','\n'); out=[]; cur=None
    for blk in re.split(r'(?m)^Classfile ',o)[1:]:
        blk=blk.split('\n',1)[1]
        blk=re.sub(r'(?ms)^Constant pool:\n.*?^\{','{',blk); keep=[]; skipping=False
        for l in blk.split('\n'):
            if re.match(r'\s+(Last modified|MD5|SHA-256|Compiled from)',l) or l.startswith('  MD5') : continue
            if l.strip()=='LineNumberTable:': skipping=True; continue
            if skipping and re.match(r'\s+line \d+: \d+',l): continue
            skipping=False
            l=re.sub(r'#\d+(?:[:.,=]#?\d*)*','#',l); keep.append(re.sub(r'\s+',' ',l))
        out.append(keep)
    return out
bad=[]
def cmp(ks):
    x,y=text([A[k] for k in ks]),text([B[k] for k in ks]); r=[]
    if len(x)!=len(ks) or len(y)!=len(ks): return ['%s: javap gave %d/%d of %d'%(ks[0],len(x),len(y),len(ks))]
    for k,p,q in zip(ks,x,y):
        if p!=q:
            d=next(((i,j) for i,j in zip(p,q) if i!=j),('length',str(len(q)-len(p)))); r.append('%s | %s | %s'%(k,d[0][:110],d[1][:110]))
    return r
ch=[ask[i:i+40] for i in range(0,len(ask),40)]
with cf.ThreadPoolExecutor(8) as ex:
    for r in ex.map(cmp,ch): bad+=r
print('same bytes',len(set(A)&set(B))-len(ask),'read closely',len(ask),'different',len(bad),'gone',len(gone),'new',len(new))
for l in (gone[:10]+new[:10]+bad[:40]): print(' ',l)
sys.exit(1 if bad or gone else 0)
