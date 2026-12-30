"""users.py <Core's classes folder or jar> <folder with mod jars> [...]: every class, method and field of Core that the mods name must still be
there. Run it with the released backports before a clean-up lands: Core is a library, and an older backport must keep working with it."""
import collections, os, struct, sys, zipfile

CORE = 'com/exiledradio/backportcore/'


def parse(b):
    """Name, superclasses, own members and what the class names elsewhere."""
    count = struct.unpack('>H', b[8:10])[0]
    pool, i, k = [None] * count, 10, 1
    while k < count:
        t = b[i]
        if t == 1:
            n = struct.unpack('>H', b[i + 1:i + 3])[0]
            pool[k] = b[i + 3:i + 3 + n].decode('utf8', 'replace')
            i += 3 + n
        elif t in (7, 8, 16, 19, 20):
            pool[k] = (t, struct.unpack('>H', b[i + 1:i + 3])[0])
            i += 3
        elif t == 15:
            i += 4
        elif t in (5, 6):
            i += 9
            k += 1
        else:
            pool[k] = (t,) + struct.unpack('>HH', b[i + 1:i + 5])
            i += 5
        k += 1
    u = lambda at: struct.unpack('>H', b[at:at + 2])[0]
    name = lambda c: pool[pool[c][1]] if c else None
    uses = set()
    for c in pool:
        if isinstance(c, tuple) and c[0] == 7:
            uses.add((pool[c[1]].lstrip('[').removeprefix('L').rstrip(';'), None, None))
        elif isinstance(c, tuple) and c[0] in (9, 10, 11):
            nt = pool[c[2]]
            uses.add((name(c[1]), pool[nt[1]], pool[nt[2]]))
    own, parents, n = name(u(i + 2)), [name(u(i + 4))], u(i + 6)
    parents += [name(u(i + 8 + 2 * j)) for j in range(n)]
    i += 8 + 2 * n
    members = {}
    for _ in range(2):
        many = u(i)
        i += 2
        for _ in range(many):
            members[pool[u(i + 2)], pool[u(i + 4)]] = u(i)
            attributes = u(i + 6)
            i += 8
            for _ in range(attributes):
                i += 6 + struct.unpack('>I', b[i + 2:i + 6])[0]
    return own, [p for p in parents if p], members, uses


def classes(path):
    if os.path.isdir(path):
        for d, _, fs in os.walk(path):
            for f in fs:
                if f.endswith('.class'):
                    yield open(os.path.join(d, f), 'rb').read()
    else:
        with zipfile.ZipFile(path) as z:
            for n in z.namelist():
                if n.endswith('.class'):
                    yield z.read(n)


core = {}
for b in classes(sys.argv[1]):
    own, parents, members, _ = parse(b)
    core[own] = parents, members


def has(owner, name, descriptor):
    """True, False, or None when a class outside Core may have it."""
    if owner not in core:
        return None
    parents, members = core[owner]
    if (name, descriptor) in members:
        return not members[name, descriptor] & 2
    answers = [has(p, name, descriptor) for p in parents if p != 'java/lang/Object']
    return True if True in answers else None if None in answers else False


gone, asked = collections.defaultdict(set), 0
for folder in sys.argv[2:]:
    for f in sorted(os.listdir(folder)):
        if not f.endswith('.jar') or f.startswith(('Backport-Core', 'BackportCore')):
            continue
        n = 0
        for b in classes(os.path.join(folder, f)):
            for owner, name, descriptor in parse(b)[3]:
                if owner.startswith(CORE):
                    n += 1
                    if owner not in core or name and has(owner, name, descriptor) is False:
                        gone[owner + (' ' + name + ' ' + descriptor if name else '')].add(f)
        if n:
            print('%6d uses  %s' % (n, f))
        asked += n
for what, who in sorted(gone.items()):
    print('GONE', what, '|', ', '.join(sorted(who)))
print('%s: %d uses of Core looked up, %d gone' % ('FAIL' if gone or not asked else 'PASS', asked, len(gone)))
sys.exit(1 if gone or not asked else 0)
