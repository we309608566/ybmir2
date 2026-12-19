// Android/WebView 启动入口：先启动可见界面，再异步加载资源和连接服务器。
import { Connection } from './net/Connection.mjs';
import { SceneManager } from './scene/SceneManager.mjs';
import { LoginScene } from './ui/LoginScene.mjs';
import { Loop } from './core/loop.mjs';
import { SCREEN_WIDTH, SCREEN_HEIGHT } from './core/config.mjs';
import { DWinManager } from './gui/manager.mjs';
import { loadResources } from './gfx/resource.mjs';
import { scheduler } from './gfx/scheduler.mjs';
import { getLib } from './image/Images.mjs';

const canvas = document.getElementById('screen');
canvas.width = SCREEN_WIDTH;
canvas.height = SCREEN_HEIGHT;
const ctx = canvas.getContext('2d');
const guiEl = document.getElementById('gui');
const winManager = new DWinManager(guiEl);

document.addEventListener('contextmenu', e => e.preventDefault());
document.addEventListener('selectstart', e => {
    if (!e.target.closest('input,textarea')) e.preventDefault();
});
document.addEventListener('dragstart', e => e.preventDefault());

function showBootMessage(message, isError = false) {
    let el = document.getElementById('boot-status');
    if (!el) {
        el = document.createElement('div');
        el.id = 'boot-status';
        el.style.cssText = 'position:absolute;left:8px;right:8px;bottom:6px;z-index:99999;'
            + 'padding:6px 9px;background:rgba(0,0,0,.78);color:#ddd;'
            + 'font:12px sans-serif;text-align:center;pointer-events:none;';
        guiEl.appendChild(el);
    }
    el.style.color = isError ? '#ff8b80' : '#d8c69a';
    el.textContent = message;
}

window.addEventListener('error', e => {
    console.error('[window.error]', e.error || e.message);
    showBootMessage('客户端脚本异常：' + (e.message || '未知错误'), true);
});
window.addEventListener('unhandledrejection', e => {
    console.error('[unhandledrejection]', e.reason);
    showBootMessage('客户端异步异常：' + (e.reason?.message || String(e.reason)), true);
});

async function init() {
    // 必须先读取原生端地址，再请求资源；之前顺序相反会请求错误主机。
    const nativeHttp = window.AndroidBridge?.getServerHttpBaseUrl?.() || '';
    const nativeWs = window.AndroidBridge?.getServerWsUrl?.() || '';
    window.MIR2_SERVER_HTTP_BASE = nativeHttp.replace(/\/$/, '');

    // WebSocket 未连接也必须显示登录场景，不能把网络故障变成黑屏。
    const conn = new Connection(nativeWs || '/ws');
    const sceneManager = new SceneManager(conn, ctx, winManager);
    const loginScene = new LoginScene(sceneManager);
    sceneManager.switchTo(loginScene);

    const loop = new Loop(() => {
        try {
            sceneManager.update(performance.now());
            sceneManager.render(ctx);
        } catch (e) {
            console.error('[render]', e);
            showBootMessage('画面渲染异常：' + (e?.message || String(e)), true);
        }
    });
    loop.start();

    window.__conn = conn;
    window.__sceneManager = sceneManager;
    window.__winManager = winManager;
    window.__scheduler = scheduler;
    window.__getLib = getLib;

    // 资源加载失败时保留界面，登录场景会显示可读状态并继续尝试背景加载。
    loadResources().then(() => {
        window.MIR2_RESOURCES_READY = true;
        showBootMessage('素材索引加载完成，正在连接游戏服务器…');
    }).catch(e => {
        console.error('[resources]', e);
        window.MIR2_RESOURCES_ERROR = e?.message || String(e);
        showBootMessage('素材索引加载失败：请检查资源服务器地址及 /resources/resources.json', true);
    });

    conn.connect().then(() => {
        showBootMessage('服务器已连接');
        console.log('[init] WebSocket connected');
    }).catch(e => {
        console.error('[connection]', e);
        showBootMessage('服务器未连接：登录界面已启动，请检查服务端地址与端口', true);
    });
}

init().catch(e => {
    console.error('[init]', e);
    showBootMessage('客户端启动失败：' + (e?.message || String(e)), true);
});
