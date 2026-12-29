# 줄이기(R8)의 규칙 — 내놓는 판(release)에만 쓴다(app/build.gradle.kts).
# 시험은 줄이지 않은 판(debug)으로 돈다. 여기 적은 것이 맞는지는 줄인 판을 실제 폰에 깔아서 본다(docs/내놓기.md §8).
#
# 대부분의 규칙은 적지 않아도 들어온다:
#   - 안드로이드 빌드 도구의 기본 규칙(proguard-android-optimize.txt)과, 매니페스트에 적힌 클래스(서비스 · 수신기 · 화면)를
#     이름 그대로 두는 규칙.
#   - 라이브러리가 제 꾸러미에 넣어 온 규칙 — 코루틴 · kotlinx.serialization · WorkManager(뒤에서 도는 일의 클래스 이름과
#     생성자를 그대로 둔다) · OkHttp · 컴포즈.
# 여기에는 이 앱의 코드 때문에 필요한 것만 적는다. 규칙을 더할 때는 까닭을 함께 적는다 — 까닭이 없는 규칙은 나중에 지울 수 없다.
#
# 이 앱은 클래스를 이름으로 찾지 않는다(리플렉션을 쓰지 않는다). 폰에 저장하는 이름은 모두 코드에 글자로 적혀 있어서 줄여도
# 바뀌지 않는다 — 설정 파일의 칸 이름(kotlinx.serialization이 번역할 때 적어 넣는다) · 데이터베이스의 열 이름 ·
# enum 값의 이름(`name`). 그런 이름을 클래스나 필드의 이름에서 얻는 코드를 새로 넣으면 여기에 규칙을 더해야 한다.

# 화면의 자리(app/Nav.kt의 Route)와 화면이 기억해 두는 값은 자바의 직렬화(java.io.Serializable)로 저장된다 — 폰이 앱을
# 정리했다가 되살릴 때 쓴다. 저장하고 되살리는 것은 같은 판 안에서 일어나므로 클래스와 필드의 이름은 짧게 바뀌어도 된다.
# 다만 직렬화는 아래 메서드들을 이름으로 찾아 부르는데, 코드에서는 아무도 부르지 않아서 R8이 쓰지 않는 것으로 보고 뺄 수 있다.
# 이 앱의 클래스에는 지금 이런 메서드가 없지만, 저장되는 값 안에 든 코틀린의 목록 · 묶음(빈 목록 등)에는 있다.
-keepclassmembers class * implements java.io.Serializable {
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# 직렬화가 Externalizable 클래스를 되살릴 때는 인자 없는 공개 생성자를 이름 없이 찾아 부른다. 코드에서는 아무도 부르지 않아서
# R8이 뺀다 — 빼면 되살릴 때 "no valid constructor"로 죽는다(저장할 때는 멀쩡하다).
# 코틀린의 buildList · buildSet · buildMap이 만든 목록 · 묶음이 이 길로 저장된다(위의 writeReplace가 그것을
# kotlin.collections.builders.SerializedCollection · SerializedMap으로 바꿔 적는다). 지금은 저장되는 값에 그런 것이 없다
# (저장하기 전에 모두 java.util.ArrayList로 옮긴다) — 나중에 하나가 섞여도 줄인 판에서만 죽는 일이 없게 미리 둔다.
-keepclassmembers class * implements java.io.Externalizable {
    public <init>();
}
