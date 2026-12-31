#!/bin/bash
# Shrinks MediaPipe with the release rules and starts the trackers on a desktop JVM. Run before every release:
# 0.1 went out blind because the tests run on code that is not shrunk. Usage: tools/check_release.sh [rules file]
set -e; cd "$(dirname "$0")/.."; RULES=${1:-app/proguard-rules.pro}; W=$(mktemp -d); trap 'rm -rf $W' EXIT; G=~/.gradle/caches
jar1() { find $G/modules-2 -name "$1" | head -1; }
for n in core vision; do unzip -qo "$(jar1 tasks-$n-1.5.0.aar)" classes.jar -d $W/$n; done
J="$(for n in flogger-0.6 flogger-system-backend-0.6 guava-27.0.1-android protobuf-javalite-4.26.1 failureaccess-1.0.1; do jar1 $n.jar; done) $W/core/classes.jar $W/vision/classes.jar"
AND=$HOME/Android/Sdk/platforms/android-34/android.jar; ALL=$HOME/.cache/android-all-14.jar
[ -f $ALL ] || curl -sf -o $ALL https://repo1.maven.org/maven2/org/robolectric/android-all/14-robolectric-10818077/android-all-14-robolectric-10818077.jar
mkdir -p $W/c $W/lib; javac -nowarn -cp "$(echo $J | tr ' ' ':'):$AND" -d $W/c tools/Probe.java app/src/main/java/com/google/android/datatransport/*.java app/src/main/java/com/google/android/datatransport/*/*.java; (cd $W/c && jar cf ../probe.jar .)
cp "$RULES" $W/r.pro; printf '\n-keep class Probe { public static void main(java.lang.String[]); }\n-dontwarn **\n' >> $W/r.pro
java -cp "$(jar1 builder-8.13.2.jar)" com.android.tools.r8.R8 --classfile --release --output $W/min.jar --lib $AND --pg-conf $W/r.pro --pg-conf app/build/intermediates/default_proguard_files/global/proguard-android-optimize.txt-8.13.2 $W/probe.jar $J 2>&1 | command grep -iE 'error|exception' || true
# a package manager that knows nothing: every abstract method answers "not found"
python3 -I - "$ALL" $W <<'PY'
import subprocess,sys,re
out=subprocess.run(['javap','-protected','-cp',sys.argv[1],'android.content.pm.PackageManager'],capture_output=True,text=True).stdout
b='public class Packages extends android.content.pm.PackageManager {\n'
for l in out.splitlines():
    m=re.match(r'\s+(public|protected) abstract (<.*?> )?(.+?) (\w+)\((.*?)\)( throws .*)?;',l)
    if not m: continue
    a=','.join(f'{t.replace("$",".")} a{i}' for i,t in enumerate(re.split(r',\s*(?![^<]*>)',m[5]))) if m[5] else ''
    r=m[3].replace('$','.'); body='return new android.content.pm.PackageInfo();' if m[4]=='getPackageInfo' else 'throw new UnsupportedOperationException("'+m[4]+'");'
    b+=f'  {m[1]} {m[2] or ""}{r} {m[4]}({a}) {{ {body} }}\n'
open(sys.argv[2]+'/Packages.java','w').write(b+'}\n')
PY
mkdir $W/p; javac -nowarn -cp $ALL -d $W/p $W/Packages.java 2>&1 | command grep -E 'error' | head -5 || true
# native functions that do nothing and answer 1, so that the Java side goes on to its end
python3 -I - $W/core/classes.jar > $W/none.c <<'PY'
import subprocess,sys,zipfile,re
names=[n[:-6].replace('/','.') for n in zipfile.ZipFile(sys.argv[1]).namelist() if n.startswith(('com/google/mediapipe/framework/','com/google/mediapipe/tasks/core/')) and n.endswith('.class')]
out=subprocess.run(['javap','-p','-cp',sys.argv[1]]+names,capture_output=True,text=True).stdout; c=''; done=set()
for l in out.splitlines():
    m=re.search(r'(?:class|interface) (com\.google[\w.$]+)',l)
    if m and not l.startswith(' '): c=m[1]
    m=re.match(r'\s+.*\bnative\b (\S+) (\w+)\(',l)
    if m:
        f='Java_'+(c+'.'+m[2]).replace('_','_1').replace('$','_00024').replace('.','_')
        if f not in done: done.add(f); print(f'long {f}() {{ return {1 if m[1] in ("long","int","boolean") else 0}; }}')
PY
gcc -shared -fPIC -o $W/lib/libmediapipe_tasks_jni.so $W/none.c
java -Djava.library.path=$W/lib -cp $W/min.jar:$W/p:$ALL Probe
