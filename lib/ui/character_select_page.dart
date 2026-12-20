import 'package:flutter/material.dart';

/// 角色选择界面；当前提供战/法/道三种本地角色入口。
class CharacterSelectPage extends StatefulWidget {
  const CharacterSelectPage({super.key, required this.onEnterGame});

  final VoidCallback onEnterGame;

  @override
  State<CharacterSelectPage> createState() => _CharacterSelectPageState();
}

class _CharacterSelectPageState extends State<CharacterSelectPage> {
  int _selected = 0;

  static const List<String> _names = ['战士', '法师', '道士'];
  static const List<String> _descriptions = [
    '近身作战 · 高防御',
    '远程法术 · 群体攻击',
    '召唤辅助 · 持续作战',
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF100707),
      appBar: AppBar(
        backgroundColor: const Color(0xFF1D0B0B),
        foregroundColor: const Color(0xFFD4AF37),
        title: const Text('选择角色'),
        centerTitle: true,
      ),
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 620),
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const Text(
                  '请选择你的职业',
                  style: TextStyle(color: Color(0xFFE6D6AD), fontSize: 17),
                ),
                const SizedBox(height: 18),
                Row(
                  children: List<Widget>.generate(3, (index) {
                    final selected = _selected == index;
                    return Expanded(
                      child: Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 6),
                        child: InkWell(
                          onTap: () => setState(() => _selected = index),
                          child: Container(
                            height: 142,
                            decoration: BoxDecoration(
                              color: selected
                                  ? const Color(0xFF3A1515)
                                  : const Color(0xFF1B0D0D),
                              border: Border.all(
                                color: selected
                                    ? const Color(0xFFD4AF37)
                                    : const Color(0xFF633030),
                                width: selected ? 2 : 1,
                              ),
                              borderRadius: BorderRadius.circular(8),
                            ),
                            child: Column(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                Icon(
                                  _iconFor(index),
                                  color: const Color(0xFFD4AF37),
                                  size: 34,
                                ),
                                const SizedBox(height: 10),
                                Text(
                                  _names[index],
                                  style: const TextStyle(
                                    color: Color(0xFFE8D8B0),
                                    fontSize: 16,
                                  ),
                                ),
                                const SizedBox(height: 5),
                                Text(
                                  _descriptions[index],
                                  style: const TextStyle(
                                    color: Color(0xFFB99B77),
                                    fontSize: 10,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    );
                  }),
                ),
                const SizedBox(height: 22),
                SizedBox(
                  width: 220,
                  height: 44,
                  child: ElevatedButton(
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFF741B1B),
                      foregroundColor: const Color(0xFFE8CB78),
                      side: const BorderSide(color: Color(0xFFD4AF37)),
                    ),
                    onPressed: widget.onEnterGame,
                    child: const Text('进入游戏'),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  IconData _iconFor(int index) {
    switch (index) {
      case 0:
        return Icons.shield;
      case 1:
        return Icons.auto_awesome;
      default:
        return Icons.nature_people;
    }
  }
}
