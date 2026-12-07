"""Compile and execute the actual game simulation with plain Java, no Android runtime."""
from pathlib import Path
import os, subprocess, shutil
root=Path(__file__).resolve().parents[1]
jdk=Path(os.environ.get('JAVA_HOME',str(Path(shutil.which('javac') or 'jdk/bin/javac').resolve().parents[1])))
out=root/'build/tests';out.mkdir(parents=True,exist_ok=True)
ext='.exe' if os.name=='nt' else ''
subprocess.run([str(jdk/'bin'/('javac'+ext)),'-encoding','UTF-8','--release','8','-d',str(out),str(root/'app/src/main/java/com/maksimdenisov/highwayrush/GameEngine.java'),str(root/'app/src/main/java/com/maksimdenisov/highwayrush/FramePolicy.java'),str(root/'app/src/main/java/com/maksimdenisov/highwayrush/RoadProjection.java'),str(root/'tests/EngineTest.java'),str(root/'tests/FramePolicyTest.java'),str(root/'tests/ProjectionTest.java')],check=True)
subprocess.run([str(jdk/'bin'/('java'+ext)),'-cp',str(out),'com.maksimdenisov.highwayrush.EngineTest'],check=True)
subprocess.run([str(jdk/'bin'/('java'+ext)),'-cp',str(out),'com.maksimdenisov.highwayrush.FramePolicyTest'],check=True)
subprocess.run([str(jdk/'bin'/('java'+ext)),'-cp',str(out),'com.maksimdenisov.highwayrush.ProjectionTest'],check=True)
