"""Build a separate same-signature Android instrumentation for reproducible frame measurements."""
from pathlib import Path
import os,subprocess,shutil,zipfile,json,argparse
root=Path(__file__).resolve().parents[1]
p=argparse.ArgumentParser();p.add_argument('--sdk',required=True);a=p.parse_args();sdk=Path(a.sdk)
jdk=Path(os.environ.get('JAVA_HOME',str(Path(shutil.which('javac')).resolve().parents[1])))
ext='.exe' if os.name=='nt' else ''
out=root/'build/probe';out.mkdir(parents=True,exist_ok=True)
def run(*args,**kwargs):subprocess.run(list(map(str,args)),check=True,**kwargs)
tool=list(sdk.glob('**/aapt2'+ext))[-1];jar=list(sdk.glob('**/android.jar'))[-1]
(out/'AndroidManifest.xml').write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.maksimdenisov.highwayrush.probe"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:label="Highway performance probe"/><instrumentation android:name="com.maksimdenisov.highwayrush.PerformanceProbe" android:targetPackage="com.maksimdenisov.highwayrush"/><instrumentation android:name="com.maksimdenisov.highwayrush.DisplayProbe" android:targetPackage="com.maksimdenisov.highwayrush"/></manifest>')
run(tool,'link','-o',out/'unsigned.apk','-I',jar,'--manifest',out/'AndroidManifest.xml')
classes=out/'classes';classes.mkdir(exist_ok=True)
run(jdk/'bin'/('javac'+ext),'-encoding','UTF-8','--release','8','-classpath',str(jar)+os.pathsep+str(root/'build/classes'),'-d',classes,root/'tools/PerformanceProbe.java',root/'tools/DisplayProbe.java')
with zipfile.ZipFile(out/'probe.jar','w') as archive:
 for f in classes.rglob('*.class'):archive.write(f,f.relative_to(classes).as_posix())
run(jdk/'bin'/('java'+ext),'-cp',tool.parent/'lib/d8.jar','com.android.tools.r8.D8','--lib',jar,'--classpath',root/'build/classes.jar','--min-api','26','--output',out,out/'probe.jar')
with zipfile.ZipFile(out/'unsigned.apk','a') as archive:archive.write(out/'classes.dex','classes.dex')
align=list(sdk.glob('**/zipalign'+ext))[-1];run(align,'-f','4',out/'unsigned.apk',out/'aligned.apk')
env=dict(os.environ,HIGHWAY_RUSH_KEY_PASSWORD=json.loads((root/'.tools/signing.json').read_text())['password'])
run(jdk/'bin'/('java'+ext),'-jar',tool.parent/'lib/apksigner.jar','sign','--ks',root/'.tools/highway-rush-release.jks','--ks-pass','env:HIGHWAY_RUSH_KEY_PASSWORD','--out',out/'probe.apk',out/'aligned.apk',env=env)
print('Probe APK:',out/'probe.apk')
