// 资源清单：从服务端 resources.json 加载图片库 / 地图 URL 映射。
let _images = {};
let _maps = {};
let _wavs = {};
let _loaded = false;

function resourceBase() { return (window.MIR2_SERVER_HTTP_BASE || '').replace(/\/$/, ''); }

export async function loadResources() {
    const base = resourceBase();
    if (!base) throw new Error('未配置资源服务器地址（MIR2_SERVER_HTTP_BASE）');
    const resp = await fetch(base + '/resources/resources.json', { cache: 'no-store' });
    if (!resp.ok) throw new Error('加载 resources.json 失败：HTTP ' + resp.status);
    const data = await resp.json();
    _images = data.images || {};
    _maps = data.maps || {};
    _wavs = data.wavs || {};
    _loaded = true;
    return data;
}

export function resourcesLoaded() { return _loaded; }
export function imageUrls(key) {
    const img = _images?.[key];
    if (!img) return null;
    return { wil: resourceBase() + '/resources/' + img.l, wix: resourceBase() + '/resources/' + img.x };
}
export function mapUrl(mapId) {
    const m = _maps?.[mapId];
    return m ? resourceBase() + '/resources/' + m : null;
}
export function wavUrl(soundId) {
    const w = _wavs?.[String(soundId)];
    return w ? resourceBase() + '/resources/' + w : null;
}
export function wavCount() { return Object.keys(_wavs).length; }
