#!/bin/bash
# Throwaway: ten passes of the new unit test, then each break it should catch.
K=app/src/main/kotlin/com/getinfinitary/app/KeyboardComesUp.kt
run() { ./gradlew :app:testDebugUnitTest --rerun --tests '*KeyboardComesUpTest' > out.txt 2>&1; code=$?; python3 - "$1" $code <<'P'
import sys,glob,re
for f in glob.glob('app/build/test-results/testDebugUnitTest/*KeyboardComesUpTest.xml'):
    s=open(f).read(); print('UNIT',sys.argv[1],'exit',sys.argv[2],re.search(r'tests="\d+" skipped="\d+" failures="\d+"',s)[0])
    for n,m in re.findall(r'<testcase name="([^"]+)"[^>]*>\s*<failure message="([^"]{0,160})',s): print('   FAILED',n,'-',m)
P
[ $code = 0 ] || grep -E "^e: |error:" out.txt | head; }
rm -f app/build/test-results/testDebugUnitTest/*.xml
for i in 1 2 3 4 5 6 7 8 9 10; do run "pass $i"; done
cp $K /tmp/K
try() { cp /tmp/K $K; python3 - "$K" "$2" "$3" <<'P'
import sys
p,a,b=sys.argv[1:]; s=open(p).read(); assert s.count(a)==1,(a,s.count(a)); open(p,'w').write(s.replace(a,b))
P
run "break: $1"; cp /tmp/K $K; }
try "never asks again" "            keyboard.show(view)
" ""
try "shows with no hide first" "            keyboard.hide(view)
" ""
try "reads only the last moment" "while (!keyboard.up(view)) delay(KEYBOARD_LOOK_MS) }" "delay(KEYBOARD_ASKED_AGAIN_MS * 2) } ?: Unit.takeIf { keyboard.up(view) }"
try "keeps asking after the field let go" "        } finally {
            over()" "        } finally {
"
try "does not watch a tap on the held field" "        window.show()
        asks.asked(view)" "        window.show()"
true
