#!/usr/bin/env python3
"""Publishes the API jars of a release to our private Maven (https://itmecasey.com/maven/).

  python3 .github/scripts/publish_maven.py --artifact bei-api --mod bei --jars api --version 2026.12.1 [--dry-run]

Looks for <mod>-<loader>-<mc>-<version>-api.jar two levels under --jars and publishes each as
com.itmecasey:<artifact>:<mc>-<loader>-<version> (jar, pom, sha1, md5), the layout Mod-Playbook/maven/publish_api.py writes.
A version that is already on the server is left alone, only classes under com/itmecasey/<mod>/api/ are accepted, and no
development tools. Uploads over ssh with MAVEN_SSH_KEY_FILE to MAVEN_SSH_TARGET; that key can only run the server's
maven-ci-publish script ("exists <artifact> <version>" and "put <artifact> <version>" with a tar on stdin).
"""
import argparse
import glob
import hashlib
import io
import os
import re
import subprocess
import sys
import tarfile
import zipfile

GROUP = 'com.itmecasey'


def ssh(command, data=None):
    cmd = ['ssh', '-o', 'BatchMode=yes', '-o', 'StrictHostKeyChecking=yes']
    if os.environ.get('MAVEN_SSH_KEY_FILE'):
        cmd += ['-i', os.environ['MAVEN_SSH_KEY_FILE'], '-o', 'IdentitiesOnly=yes']
    cmd += [os.environ['MAVEN_SSH_TARGET'], command]
    return subprocess.run(cmd, input=data, capture_output=True, timeout=600)


def check_jar(data, prefix):
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        classes = [n for n in z.namelist() if n.endswith('.class')]
    if not classes:
        sys.exit('The jar has no classes')
    if any('/dev/' in n for n in classes):
        sys.exit('The jar holds development tools')
    outside = [n for n in classes if not n.startswith(prefix)]
    if outside:
        sys.exit('The jar holds classes outside %s (first: %s)' % (prefix, outside[0]))
    return len(classes)


def pom(artifact, version):
    return ('<?xml version="1.0" encoding="UTF-8"?>\n<project xmlns="http://maven.apache.org/POM/4.0.0">\n'
            '  <modelVersion>4.0.0</modelVersion>\n  <groupId>%s</groupId>\n  <artifactId>%s</artifactId>\n'
            '  <version>%s</version>\n  <packaging>jar</packaging>\n  <name>%s</name>\n</project>\n'
            % (GROUP, artifact, version, artifact)).encode()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--artifact', required=True)
    ap.add_argument('--mod', required=True, help='the mod id in the jar names and the api package')
    ap.add_argument('--jars', required=True)
    ap.add_argument('--version', required=True)
    ap.add_argument('--dry-run', action='store_true')
    args = ap.parse_args()

    name_re = re.compile(r'^%s-(fabric|forge|neoforge)-(\d+\.\d+(?:\.\d+)?)-%s-api\.jar$' % (re.escape(args.mod), re.escape(args.version)))
    prefix = 'com/itmecasey/%s/api/' % args.mod
    jars = sorted(glob.glob(os.path.join(args.jars, '*', '*-api.jar')) + glob.glob(os.path.join(args.jars, '*-api.jar')))
    if not jars:
        sys.exit('No api jars in %s' % args.jars)
    failed = 0
    for path in jars:
        m = name_re.match(os.path.basename(path))
        if not m:
            sys.exit('Unexpected jar name: %s' % os.path.basename(path))
        loader, mc = m.groups()
        version = '%s-%s-%s' % (mc, loader, args.version)
        name = '%s-%s' % (args.artifact, version)
        with open(path, 'rb') as f:
            jar = f.read()
        classes = check_jar(jar, prefix)
        print('%s:%s:%s (%d classes, %d KiB)' % (GROUP, args.artifact, version, classes, len(jar) // 1024))
        if args.dry_run:
            continue
        out = ssh('exists %s %s' % (args.artifact, version))
        if out.returncode != 0:
            print('ssh failed: %s' % out.stderr.decode(errors='replace')[:300]); failed += 1; continue
        if out.stdout.decode().strip() == 'yes':
            print('  already on the server, left as it is'); continue
        p = pom(args.artifact, version)
        files = {name + '.jar': jar, name + '.jar.sha1': hashlib.sha1(jar).hexdigest().encode(),
                 name + '.jar.md5': hashlib.md5(jar).hexdigest().encode(), name + '.pom': p,
                 name + '.pom.sha1': hashlib.sha1(p).hexdigest().encode(), name + '.pom.md5': hashlib.md5(p).hexdigest().encode()}
        buf = io.BytesIO()
        with tarfile.open(fileobj=buf, mode='w') as tar:
            for fname, data in files.items():
                info = tarfile.TarInfo(fname)
                info.size = len(data); info.mode = 0o644
                tar.addfile(info, io.BytesIO(data))
        done = ssh('put %s %s' % (args.artifact, version), data=buf.getvalue())
        if done.returncode != 0:
            print('  upload failed: %s' % done.stderr.decode(errors='replace')[:300]); failed += 1
        else:
            print('  uploaded')
    if failed:
        sys.exit('%d jar(s) not published' % failed)


if __name__ == '__main__':
    main()
