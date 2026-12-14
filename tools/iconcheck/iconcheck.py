"""Icons, names and placed blocks with features switched off, in a real client (selftest/iconcheck/IconCheckMod).

    python iconcheck.py <game folder> <profile>...

The game folder has mods/ (Core, the backports, the iconcheck jar, Fluidlogged API) and launch.bat, which starts the game
and returns when it closes. Its config folder is wiped for every run. Profiles:
    on          every setting as shipped
    enabled     every feature's own switch ("enabled") off
    off         every on/off setting off
    supplied    as off, with every block Core can supply registered (supplied_blocks.txt)
    reopen      a world made with everything on, holding every block, opened again with every feature's switch off
    each        each on/off setting that takes a restart off on its own: one of every mod per run
A backport's advancement Forge cannot load also fails a run. Run "on" first: it writes the settings the other profiles switch off. Never runs beside another game (javaw.exe).
"""
import os
import re
import shutil
import subprocess
import sys
import time

GAME = os.path.abspath(sys.argv[1])
CONFIG = os.path.join(GAME, 'config')
CLEAN = os.path.join(GAME, 'config-clean')
CORE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
LIMIT = 900


def running_game():
    out = subprocess.run(['tasklist', '/FI', 'IMAGENAME eq javaw.exe'], capture_output=True, text=True).stdout
    return 'javaw.exe' in out


def toggles():
    out = []
    with open(os.path.join(GAME, 'iconcheck', 'on.txt'), encoding='utf-8') as f:
        for line in f:
            if line.startswith('TOGGLE '):
                file, category, key, value, restart = line[7:].strip().split('|')
                out.append((file, category, key, value == 'true', restart == 'true'))
    return out


def set_off(wanted):
    """Switches (file, category, key)s off in the config folder; every one must be found."""
    left = set(wanted)
    for file in {w[0] for w in wanted}:
        path = os.path.join(CONFIG, file)
        with open(path, encoding='utf-8', newline='') as f:
            lines = f.read().split('\n')
        stack = []
        for i, line in enumerate(lines):
            text = line.strip()
            if text.startswith('#'):
                continue
            m = re.match(r'^("?)([^"{]+)\1 \{$', text)
            if m:
                stack.append(m.group(2))
            elif text == '}':
                stack.pop()
            m = re.match(r'^B:("?)([^"=]+)\1=(true|false)$', text)
            if m and (file, '.'.join(stack), m.group(2)) in left:
                left.discard((file, '.'.join(stack), m.group(2)))
                lines[i] = line.replace('=true', '=false')
        with open(path, 'w', encoding='utf-8', newline='') as f:
            f.write('\n'.join(lines))
    if left:
        raise SystemExit('not in the config files: %s' % sorted(left))


def run(label, off, world=False, supplied=False, reopen=False):
    if running_game():
        raise SystemExit('a game is running (javaw.exe): stopped before ' + label)
    shutil.rmtree(CONFIG, ignore_errors=True)
    if off is not None:
        shutil.copytree(CLEAN, CONFIG)
        set_off(off)
    os.makedirs(os.path.join(CONFIG, 'backportcore'), exist_ok=True)
    with open(os.path.join(CONFIG, 'backportcore', 'options.txt'), 'w') as f:
        f.write('backportcore:onboard_accessibility:false\n')
    with open(os.path.join(CONFIG, 'backportcore', 'iconcheck.txt'), 'w') as f:
        f.write(label + '\n' + ('world\n' if world else '') + ('reopen\n' if reopen else ''))
    if supplied:
        table = os.path.join(CORE, 'src', 'main', 'resources', 'assets', 'backportcore', 'supplied', 'blocks.txt')
        with open(table, encoding='utf-8') as f, open(os.path.join(CONFIG, 'backportcore', 'supplied_blocks.txt'), 'w') as out:
            for line in f:
                if line.strip() and not line.startswith('#') and '\t' in line:
                    out.write(line.split('\t')[0] + '\n')
    result = os.path.join(GAME, 'iconcheck', label + '.txt')
    if os.path.exists(result):
        os.remove(result)
    start = time.time()
    game = subprocess.Popen(['cmd', '/c', os.path.join(GAME, 'launch.bat')], cwd=GAME)
    while game.poll() is None:
        time.sleep(2)
        if running_game() or time.time() - start > LIMIT:
            subprocess.run(['taskkill', '/T', '/F', '/PID', str(game.pid)], capture_output=True)
            raise SystemExit('%s stopped: %s' % (label, 'a game started' if running_game() else 'no result in %d s' % LIMIT))
    shutil.copy(os.path.join(GAME, 'client.log'), os.path.join(GAME, 'iconcheck', label + '.log'))
    if not os.path.exists(result):
        raise SystemExit(label + ': no result; see iconcheck/' + label + '.log')
    with open(result, encoding='utf-8') as f:
        lines = f.read().splitlines()
    print('%s (%d s)' % (lines[0], time.time() - start), flush=True)
    for line in [l for l in lines if l.startswith('FAIL ')][:60]:
        print('   ' + line[:300], flush=True)
    with open(os.path.join(GAME, 'client.log'), encoding='utf-8', errors='replace') as f:
        log = f.read()
    bad = re.findall(r'Parsing error loading built-in advancement \S+|Couldn\'t load advancement \S+|Could not read the campfire.*', log)
    if label in ('on', 'before'):  # everything on: nothing to leave out
        bad += re.findall(r'\]: \d+ advancements of switched-off features.*', log)
    for line in bad[:20]:
        print('   FAIL log: ' + line[:200], flush=True)
    if off is None:
        shutil.rmtree(CLEAN, ignore_errors=True)
        shutil.copytree(CONFIG, CLEAN)
        for name in ('iconcheck.txt', 'supplied_blocks.txt'):
            path = os.path.join(CLEAN, 'backportcore', name)
            if os.path.exists(path):
                os.remove(path)
    return ' fail=0' in lines[0] and not bad


def main():
    ok = True
    os.makedirs(os.path.join(GAME, 'iconcheck'), exist_ok=True)
    for profile in sys.argv[2:]:
        if profile == 'on':
            ok &= run('on', None, world=True)
        elif profile == 'enabled':
            ok &= run('enabled', [t[:3] for t in toggles() if t[2] == 'enabled'], world=True)
        elif profile == 'off':
            ok &= run('off', [t[:3] for t in toggles()], world=True)
        elif profile == 'supplied':
            ok &= run('supplied', [t[:3] for t in toggles()], world=True, supplied=True)
        elif profile == 'reopen':
            ok &= run('before', [], world=True)
            ok &= run('reopen', [t[:3] for t in toggles() if t[2] == 'enabled'], world=True, reopen=True)
        elif profile.startswith('each'):
            per = {}
            for t in toggles():
                if t[3] and t[4]:
                    per.setdefault(t[0], []).append(t[:3])
            first = int(profile[5:] or 0) if profile.startswith('each:') else 0
            for i in range(first, max(len(v) for v in per.values())):
                off = [v[i] for v in per.values() if i < len(v)]
                print('each-%d off: %s' % (i, ', '.join('/'.join(t) for t in off)), flush=True)
                ok &= run('each-%d' % i, off, world=True)
        else:
            raise SystemExit('no such profile: ' + profile)
    print('ICONCHECK ' + ('OK' if ok else 'FAILED'), flush=True)
    sys.exit(0 if ok else 1)


main()
