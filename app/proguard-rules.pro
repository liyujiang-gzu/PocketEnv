# ---------------------------------------------------------------------------
# R8 / 资源压缩 keep 规则
#
# 原则：只保留运行时按字符串或 JNI 符号查找、静态分析看不到的入口；
# 其余代码交给 R8 正常裁剪与混淆。
# ---------------------------------------------------------------------------

# termux terminal-emulator 的 JNI 入口。
# libtermux.so 以 Java_com_termux_terminal_JNI_* 静态符号查找方法，类名/方法名
# 一旦被 R8 改写就会 UnsatisfiedLinkError（终端创建、读写、等待退出全部失效）。
-keep class com.termux.terminal.JNI {
    *;
}

# proot / prootloader 是随 jniLibs 分发的原生 ELF，由 Runtime.exec 直接执行，
# 不经过 JVM；R8 不会处理，也无需 keep 规则。

# Navigation 3 用 kotlinx.serialization 持久化回退栈。KSerializer 的
# serialize/deserialize 由框架通过接口调用，R8 在 release 下可能误判为未使用并裁掉，
# 导致设置页创建/保存回退栈时抛 NoSuchMethodError 或 AbstractMethodError。
-keep class * implements kotlinx.serialization.KSerializer { *; }
-keep @kotlinx.serialization.Serializable class dev.ubox.pocketenv.** { *; }

# 本项目当前没有反射、动态代理、ServiceLoader 等按名称查找的入口。
# 若后续引入，请在此补充对应 keep 规则，并同步 docs/pitfalls.md。
