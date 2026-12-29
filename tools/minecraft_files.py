"""Finds the Minecraft files the other tools read. No path is written in a tool: each place comes from an environment variable, and a tool
stops with a sentence that says which one to set.

  MC_JARS         a folder with a folder for each version, holding client.jar or <version>.jar. The launcher's own .minecraft/versions works.
  MC_ASSETS       the launcher's assets folder (.minecraft/assets): sounds and languages.
  MC_1122_SOURCE  1.12.2's decompiled source with MCP names, the folder that holds net/.
  JAVA_8, JAVA_17, JAVA_21, JAVA_25   JDK folders, for running the data generators of the game.
"""
import os
import re
import sys

EXE = '.exe' if os.name == 'nt' else ''


def folder(variable, what):
    """The folder a variable names, or an end with an explanation."""
    path = os.environ.get(variable)
    if not path:
        sys.exit('Set the environment variable %s to %s. tools/README.md lists all of them.' % (variable, what))
    if not os.path.isdir(path):
        sys.exit('%s is set to %s, which is not a folder. It should be %s.' % (variable, path, what))
    return path


def jars():
    return folder('MC_JARS', 'a folder with <version>/client.jar or <version>/<version>.jar (such as .minecraft/versions)')


def assets():
    return folder('MC_ASSETS', "the launcher's assets folder (.minecraft/assets)")


def source_1122():
    return folder('MC_1122_SOURCE', "the folder with 1.12.2's decompiled source, the one that holds net/")


def java(version, program='java'):
    """A program of the JDK of this version."""
    return os.path.join(folder('JAVA_%d' % version, 'the folder of a JDK %d' % version), 'bin', program + EXE)


def jar(version, side='client'):
    """The game's jar of a version. The version's folder may have words around the number ("minecraft-1.20.6")."""
    root = jars()
    named = re.compile(r'(?:^|.*-)%s(?:-.*)?$' % re.escape(version))
    for name in sorted((n for n in os.listdir(root) if named.match(n)), key=lambda n: (n != version, n != 'minecraft-' + version, len(n), n)):
        for file in (side + '.jar', '%s-%s.jar' % (side, version), version + '.jar' if side == 'client' else None):
            if file and os.path.isfile(os.path.join(root, name, file)):
                return os.path.join(root, name, file)
    sys.exit("No %s jar of Minecraft %s in %s: put it in %s/%s.jar there." % (side, version, root, version, side))


class ClientJars(dict):
    """Client jars by version, each looked for when it is first asked for."""

    def __missing__(self, version):
        self[version] = jar(version)
        return self[version]
