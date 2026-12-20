import 'dart:ui';

/// 透明点击热区：只处理输入，不绘制任何按钮或装饰。
class HitArea {
  const HitArea(this.rect, this.actionId);

  final Rect rect;
  final String actionId;

  bool contains(Offset position) => rect.contains(position);
}

/// 登录界面的原版坐标热区。
///
/// 注意：下面坐标目前是可运行的初始配置，不是已从用户设备的
/// Prguse.wil 登录画面实测出的最终坐标。拿到对应原版界面截图/素材后
/// 应按背景图实际尺寸校准，不能把示例坐标当作已验证数据。
class LoginSceneHitAreas {
  LoginSceneHitAreas._();

  // 对应 Prguse.wil 中账号输入栏的预留位置（待实物素材校准）。
  static const HitArea accountInput =
      HitArea(Rect.fromLTWH(312, 294, 192, 34), 'account_input');

  // 对应 Prguse.wil 中密码输入栏的预留位置（待实物素材校准）。
  static const HitArea passwordInput =
      HitArea(Rect.fromLTWH(312, 336, 192, 34), 'password_input');

  // 对应 Prguse.wil 中开始/进入游戏按钮的位置；热区透明，不绘制按钮。
  static const HitArea startGame =
      HitArea(Rect.fromLTWH(285, 420, 230, 58), 'start_game');

  // 对应 Prguse.wil 中退出游戏按钮的位置；热区透明，不绘制按钮。
  static const HitArea exitGame =
      HitArea(Rect.fromLTWH(535, 420, 90, 58), 'exit_game');

  static const List<HitArea> all = <HitArea>[
    accountInput,
    passwordInput,
    startGame,
    exitGame,
  ];

  static String? hitTest(Offset position) {
    for (final area in all) {
      if (area.contains(position)) return area.actionId;
    }
    return null;
  }
}
