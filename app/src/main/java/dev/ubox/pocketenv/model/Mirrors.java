package dev.ubox.pocketenv.model;

import dev.ubox.pocketenv.R;

/**
 * 软件源的可选项集合。
 *
 * <p>设置页与首次安装初始化共用同一份配置，避免两处选项漂移。目前只抽出
 * APT 源；未来若初始化流程也需要 npm/PyPI/Go 源，可继续在此扩充。
 */
public final class Mirrors {
  private Mirrors() {}

  /** APT 源：切换走 ubox-mirror。 */
  public static final MirrorOption[] APT = {
    new MirrorOption("official", R.string.mirror_official, "ports.ubuntu.com",
        "ports.ubuntu.com", "mirror"),
    new MirrorOption("tuna", R.string.mirror_tuna, "mirrors.tuna.tsinghua.edu.cn",
        "mirrors.tuna.tsinghua.edu.cn", "mirror"),
    new MirrorOption("ustc", R.string.mirror_ustc, "mirrors.ustc.edu.cn",
        "mirrors.ustc.edu.cn", "mirror"),
    new MirrorOption("aliyun", R.string.mirror_aliyun, "mirrors.aliyun.com",
        "mirrors.aliyun.com", "mirror"),
  };
}
