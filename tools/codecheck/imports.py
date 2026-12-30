"""imports.py <source folder> [--dry] [--skip file]: writes full class names in code as imports, where the short name can only mean that class.
Comments and strings stay as they are. A name stays full when the short one is taken: another import, a class of the same package,
a type declared in the file, a word the file already uses, or a pair File.java:Name in the skip file (what the compiler or
sameclasses.py refused). Prove each run with sameclasses.py: the built classes must be the same apart from line numbers."""
import re,sys,os,collections
root=sys.argv[1]; dry='--dry' in sys.argv
skip=set()
if '--skip' in sys.argv: skip=set(l.strip() for l in open(sys.argv[sys.argv.index('--skip')+1],encoding='utf8') if l.strip())
TOK=re.compile(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'',re.S)
FQ=re.compile(r'(?<![\w.$"])((?:com|net|org|java|javax|io|it)\.(?:[a-z_]\w*\.)*)([A-Z]\w*)')
files=[]
for d,_,fs in os.walk(root):
    for f in fs:
        if f.endswith('.java') and f!='package-info.java': files.append(os.path.join(d,f))
pk=collections.defaultdict(set); src={}
for f in files:
    s=open(f,encoding='utf8',newline='').read(); src[f]=s
    m=re.search(r'^package ([\w.]+);',s,re.M)
    if m: pk[m.group(1)].add(os.path.basename(f)[:-5])
LANG=set('Object String Class Integer Long Short Byte Character Boolean Float Double Number Math System Thread Runnable Iterable Comparable Override Deprecated Error Exception Throwable Void Process Package Module Record Enum Cloneable Readable Appendable'.split())
left=collections.Counter(); done=0; changed=0
for f in files:
    s=src[f]; nl='\r\n' if '\r\n' in s else '\n'; t=s.replace('\r\n','\n')
    m=re.search(r'^package ([\w.]+);\n',t,re.M)
    if not m: continue
    me=m.group(1); imps=re.findall(r'^import ([\w.]+)\.(\w+);',t,re.M); have={n:p for p,n in imps}
    stat=set(n for n in re.findall(r'^import static [\w.]+\.(\w+);',t,re.M))
    last=[x.end() for x in re.finditer(r'^import [^\n]*;\n',t,re.M)]; bodyAt=last[-1] if last else m.end()
    body=t[bodyAt:]
    parts=[]; i=0
    for k in TOK.finditer(body): parts.append((True,body[i:k.start()])); parts.append((False,k.group())); i=k.end()
    parts.append((True,body[i:]))
    code=' '.join(p for c,p in parts if c)
    bare=set(re.findall(r'(?<![\w.$])([A-Z]\w*)',FQ.sub(' ',code)))
    declared=set(re.findall(r'\b(?:class|interface|enum|@interface)\s+(\w+)',code))|set(re.findall(r'<\s*(\w+)\s+(?:extends|super)',code))|set(re.findall(r'[<,]\s*([A-Z])\s*[,>]',code))
    want=collections.defaultdict(collections.Counter)
    for a in FQ.finditer(code): want[a.group(2)][a.group(1)[:-1]]+=1
    use={}; add=set(); b=os.path.basename(f)
    for n,ps in want.items():
        if n in declared or n in stat or b+':'+n in skip or n in LANG and not all(p=='java.lang' for p in ps): left[n]+=sum(ps.values()); continue
        if n in have: use[n]=have[n]; continue
        p=ps.most_common(1)[0][0]
        if p==me or p=='java.lang':
            use[n]=p; continue
        if n in pk[me] or n in bare: left[n]+=sum(ps.values()); continue
        use[n]=p; add.add((p,n))
    if not use: continue
    def rep(a):
        global done
        if use.get(a.group(2))==a.group(1)[:-1]: done+=1; return a.group(2)
        return a.group(0)
    nb=''.join(FQ.sub(rep,p) if c else p for c,p in parts)
    if nb==body and not add: continue
    changed+=1
    if last:
        # each new import goes in its place inside the block of its own root (com, net, java...), else after the last block
        L=t[:bodyAt].split('\n')[:-1]
        for p,n in sorted(add):
            line='import %s.%s;'%(p,n); r=p.split('.')[0]
            same=[j for j,x in enumerate(L) if x.startswith('import '+r+'.')]
            if same:
                at=next((j for j in same if L[j]>line),same[-1]+1); L.insert(at,line)
            else:
                order=['com','net','org','it','io','java','javax']; k=order.index(r) if r in order else 2
                allimp=[j for j,x in enumerate(L) if x.startswith('import ') and not x.startswith('import static ')]
                later=[j for j in allimp if (order.index(L[j][7:].split('.')[0]) if L[j][7:].split('.')[0] in order else 2)>k]
                if later: L[later[0]:later[0]]=[line,'']
                else: L[(allimp or [len(L)-1])[-1]+1:(allimp or [len(L)-1])[-1]+1]=['',line]
        head='\n'.join(L)+'\n'
    else: head=t[:bodyAt]+('\n'+''.join('import %s.%s;\n'%x for x in sorted(add)) if add else '')
    if not dry: open(f,'w',encoding='utf8',newline='').write((head+nb).replace('\n',nl))
print('files changed',changed,'names shortened',done,'left full',sum(left.values()),left.most_common(12))
