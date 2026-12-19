// WIL 图片库懒加载管理器。
import { WIL } from '../gfx/wil.mjs';
import { imageUrls } from '../gfx/resource.mjs';

const cache = new Map();
export function getLib(key) {
    const urls = imageUrls(key);
    if (!urls) return null;
    const cached = cache.get(key);
    if (cached && cached.wilUrl === urls.wil && cached.wixUrl === urls.wix) return cached.lib;
    const lib = new WIL(urls.wil, urls.wix);
    cache.set(key, { wilUrl: urls.wil, wixUrl: urls.wix, lib });
    return lib;
}
export async function getTexture(key, index) {
    const lib = getLib(key);
    if (!lib) return null;
    return lib.getTexture(index);
}
