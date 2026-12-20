import 'package:flutter/material.dart';

import '../game_config.dart';

/// 左上角半透明调试面板。Slider 直接更新全局数值配置。
class DebugPanel extends StatefulWidget {
  const DebugPanel({super.key});

  @override
  State<DebugPanel> createState() => _DebugPanelState();
}

class _DebugPanelState extends State<DebugPanel> {
  late double _movementSpeed;
  late double _attackFrameDuration;

  @override
  void initState() {
    super.initState();
    _movementSpeed = GameConfig.movementSpeed;
    _attackFrameDuration = GameConfig.attackFrameDuration;
  }

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.transparent,
      child: Container(
        width: 246,
        padding: const EdgeInsets.fromLTRB(12, 8, 12, 6),
        decoration: BoxDecoration(
          color: const Color(0xCC170909),
          borderRadius: BorderRadius.circular(9),
          border: Border.all(color: const Color(0xAA8B2525), width: 1),
        ),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              '调试参数',
              style: TextStyle(
                color: Color(0xFFD4AF37),
                fontSize: 12,
                fontWeight: FontWeight.bold,
              ),
            ),
            Row(
              children: [
                const SizedBox(
                  width: 76,
                  child: Text('移动速度', style: _labelStyle),
                ),
                Expanded(
                  child: Slider(
                    min: 1.0,
                    max: 5.0,
                    divisions: 40,
                    value: _movementSpeed,
                    activeColor: const Color(0xFFD4AF37),
                    inactiveColor: const Color(0xFF684040),
                    onChanged: (value) {
                      setState(() {
                        _movementSpeed = value;
                        GameConfig.movementSpeed = value;
                      });
                    },
                  ),
                ),
                SizedBox(
                  width: 34,
                  child: Text(
                    _movementSpeed.toStringAsFixed(1),
                    style: _valueStyle,
                  ),
                ),
              ],
            ),
            Row(
              children: [
                const SizedBox(
                  width: 76,
                  child: Text('攻击速度', style: _labelStyle),
                ),
                Expanded(
                  child: Slider(
                    min: 0.05,
                    max: 0.5,
                    divisions: 45,
                    value: _attackFrameDuration,
                    activeColor: const Color(0xFFD4AF37),
                    inactiveColor: const Color(0xFF684040),
                    onChanged: (value) {
                      setState(() {
                        _attackFrameDuration = value;
                        GameConfig.attackFrameDuration = value;
                      });
                    },
                  ),
                ),
                SizedBox(
                  width: 34,
                  child: Text(
                    _attackFrameDuration.toStringAsFixed(2),
                    style: _valueStyle,
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  static const TextStyle _labelStyle = TextStyle(
    color: Color(0xFFE5D6B5),
    fontSize: 11,
  );

  static const TextStyle _valueStyle = TextStyle(
    color: Color(0xFFD4AF37),
    fontSize: 10,
    fontFeatures: [],
  );
}
