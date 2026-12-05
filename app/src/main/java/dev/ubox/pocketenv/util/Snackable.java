package dev.ubox.pocketenv.util;

/**
 * 具备瞬时反馈能力的 Activity：暴露 {@link SnackbarMixin} 供工具类（如 {@link Async} 的默认错误回调）
 * 在拿不到具体 Activity 类型时也能把消息投递到 Snackbar 而非 Toast。
 */
public interface Snackable {
  SnackbarMixin snackbar();
}
