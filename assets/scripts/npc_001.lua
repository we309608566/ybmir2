-- 比奇省新手引导 NPC
-- NPC 001：对话脚本入口由 Dart ScriptEngine.callFunction("onTalk", [npcId]) 调用。

function onTalk(npcId)
    printLog("NPC 001: 勇士，你终于来了！")

    return {
        text = "欢迎来到比奇省，年轻的战士。",
        options = {
            {
                text = "接受任务：击杀10只鸡",
                action = "accept_quest"
            },
            {
                text = "离开",
                action = "close"
            }
        }
    }
end
