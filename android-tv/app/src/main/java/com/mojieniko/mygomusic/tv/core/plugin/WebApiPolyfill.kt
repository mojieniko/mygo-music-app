package com.mojieniko.mygomusic.tv.core.plugin

/**
 * 注入 QuickJS 的标准 Web APIs（1:1 对照 `PluginEngine.swift`，并兼容 QuickJS 异步微任务与无 FinalizationRegistry 环境）。
 */
object WebApiPolyfill {
    val SCRIPT: String = """
        (function() {
            function __fmtLog(args) {
                const parts = [];
                for (let i = 0; i < args.length; i++) {
                    const v = args[i];
                    if (v === undefined) parts.push('undefined');
                    else if (v === null) parts.push('null');
                    else if (typeof v === 'object') { try { parts.push(JSON.stringify(v)); } catch (_) { parts.push(String(v)); } }
                    else parts.push(String(v));
                }
                return parts.join(' ');
            }
            if (typeof globalThis.console === 'undefined') {
                globalThis.console = {
                    log() { if (typeof __nativeLog === 'function') __nativeLog('debug', __fmtLog(arguments)); },
                    info() { if (typeof __nativeLog === 'function') __nativeLog('debug', __fmtLog(arguments)); },
                    debug() { if (typeof __nativeLog === 'function') __nativeLog('debug', __fmtLog(arguments)); },
                    warn() { if (typeof __nativeLog === 'function') __nativeLog('warn', __fmtLog(arguments)); },
                    error() { if (typeof __nativeLog === 'function') __nativeLog('error', __fmtLog(arguments)); }
                };
            }
            const __timers = new Map();
            let __timerId = 1;
            globalThis.__fireTimer = function(id) {
                const entry = __timers.get(id);
                if (!entry) return;
                if (!entry.repeat) __timers.delete(id);
                try { entry.fn.apply(null, entry.args); } catch (e) { console.error(String(e)); }
            };
            globalThis.setTimeout = function(fn, ms) {
                if (typeof fn === 'string') fn = new Function(fn);
                const args = Array.prototype.slice.call(arguments, 2);
                const id = __timerId++;
                __timers.set(id, { fn, args, repeat: false });
                __nativeScheduleTimer(id, Number(ms) || 0, false);
                return id;
            };
            globalThis.setInterval = function(fn, ms) {
                if (typeof fn === 'string') fn = new Function(fn);
                const args = Array.prototype.slice.call(arguments, 2);
                const id = __timerId++;
                __timers.set(id, { fn, args, repeat: true });
                __nativeScheduleTimer(id, Number(ms) || 0, true);
                return id;
            };
            globalThis.clearTimeout = function(id) { __timers.delete(id); __nativeClearTimer(Number(id) || 0); };
            globalThis.clearInterval = function(id) { __timers.delete(id); __nativeClearTimer(Number(id) || 0); };

            if (typeof globalThis.queueMicrotask !== 'function') {
                globalThis.queueMicrotask = function(fn) { Promise.resolve().then(fn); };
            }
            if (typeof globalThis.performance === 'undefined') {
                globalThis.performance = { now: function() { return __nativePerformanceNow(); } };
            }
            if (typeof globalThis.DOMException === 'undefined') {
                globalThis.DOMException = class DOMException extends Error {
                    constructor(message, name) { super(message || ''); this.name = name || 'Error'; }
                };
            }

            if (typeof globalThis.AbortSignal === 'undefined') {
                globalThis.AbortSignal = class AbortSignal {
                    constructor() {
                        this.aborted = false;
                        this.reason = undefined;
                        this.onabort = null;
                        this._listeners = [];
                        this._children = [];
                    }
                    addEventListener(type, fn, opts) {
                        if (type !== 'abort' || typeof fn !== 'function') return;
                        this._listeners.push({ fn, once: !!(opts && opts.once) });
                    }
                    removeEventListener(type, fn) {
                        if (type !== 'abort') return;
                        this._listeners = this._listeners.filter(it => it.fn !== fn);
                    }
                    dispatchEvent(ev) {
                        if (typeof this.onabort === 'function') { try { this.onabort(ev); } catch (_) {} }
                        const cur = this._listeners.slice();
                        this._listeners = this._listeners.filter(it => !it.once);
                        for (const it of cur) { try { it.fn.call(this, ev); } catch (_) {} }
                        return true;
                    }
                    throwIfAborted() { if (this.aborted) throw this.reason; }
                    _triggerAbort(reason) {
                        if (this.aborted) return;
                        const why = reason !== undefined ? reason : new DOMException('The operation was aborted.', 'AbortError');
                        this.aborted = true;
                        this.reason = why;
                        const kids = this._children.slice();
                        this._children = [];
                        for (const k of kids) { k._triggerAbort(why); }
                        this.dispatchEvent({ type: 'abort', target: this });
                    }
                    static any(signals) {
                        const result = new AbortSignal();
                        for (const s of signals) {
                            if (s.aborted) { result._triggerAbort(s.reason); return result; }
                        }
                        for (const s of signals) { s._children.push(result); }
                        return result;
                    }
                    static abort(reason) { const s = new AbortSignal(); s._triggerAbort(reason); return s; }
                    static timeout(ms) {
                        const s = new AbortSignal();
                        setTimeout(() => s._triggerAbort(new DOMException('The operation timed out.', 'TimeoutError')), ms);
                        return s;
                    }
                };
            }
            if (typeof globalThis.AbortController === 'undefined') {
                globalThis.AbortController = class AbortController {
                    constructor() { this.signal = new AbortSignal(); }
                    abort(reason) { this.signal._triggerAbort(reason); }
                };
            }

            const __B64_CHARS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
            const __B64_LUT = new Uint8Array(128);
            __B64_LUT.fill(255);
            for (let i = 0; i < __B64_CHARS.length; i++) __B64_LUT[__B64_CHARS.charCodeAt(i)] = i;

            function bytesToB64(bytes) {
                const u8 = bytes instanceof Uint8Array
                    ? bytes
                    : (ArrayBuffer.isView(bytes) ? new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength) : new Uint8Array(bytes));
                const len = u8.length;
                if (len === 0) return '';
                let out = '';
                let i = 0;
                while (i + 2 < len) {
                    const n = (u8[i] << 16) | (u8[i + 1] << 8) | u8[i + 2];
                    out += __B64_CHARS[(n >>> 18) & 63]
                        + __B64_CHARS[(n >>> 12) & 63]
                        + __B64_CHARS[(n >>> 6) & 63]
                        + __B64_CHARS[n & 63];
                    i += 3;
                }
                const rem = len - i;
                if (rem === 1) {
                    const n = u8[i] << 16;
                    out += __B64_CHARS[(n >>> 18) & 63]
                        + __B64_CHARS[(n >>> 12) & 63]
                        + '==';
                } else if (rem === 2) {
                    const n = (u8[i] << 16) | (u8[i + 1] << 8);
                    out += __B64_CHARS[(n >>> 18) & 63]
                        + __B64_CHARS[(n >>> 12) & 63]
                        + __B64_CHARS[(n >>> 6) & 63]
                        + '=';
                }
                return out;
            }

            function b64ToBytes(b64) {
                const s = String(b64 || '').replace(/[\t\n\f\r ]+/g, '');
                const len = s.length;
                if (len === 0) return new Uint8Array(0);
                let pad = 0;
                if (s.charCodeAt(len - 1) === 61) pad++;
                if (len > 1 && s.charCodeAt(len - 2) === 61) pad++;
                const outLen = Math.max(0, ((len * 3) >> 2) - pad);
                const out = new Uint8Array(outLen);
                let p = 0;
                for (let i = 0; i < len; i += 4) {
                    const c0 = s.charCodeAt(i);
                    const c1 = i + 1 < len ? s.charCodeAt(i + 1) : 61;
                    const c2 = i + 2 < len ? s.charCodeAt(i + 2) : 61;
                    const c3 = i + 3 < len ? s.charCodeAt(i + 3) : 61;
                    const a = c0 < 128 ? __B64_LUT[c0] : 255;
                    const b = c1 < 128 ? __B64_LUT[c1] : 255;
                    const c = c2 === 61 ? 0 : (c2 < 128 ? __B64_LUT[c2] : 255);
                    const d = c3 === 61 ? 0 : (c3 < 128 ? __B64_LUT[c3] : 255);
                    if (a === 255 || b === 255 || (c2 !== 61 && c === 255) || (c3 !== 61 && d === 255)) {
                        throw new DOMException('Invalid base64 character', 'InvalidCharacterError');
                    }
                    const n = (a << 18) | (b << 12) | (c << 6) | d;
                    if (p < outLen) out[p++] = (n >>> 16) & 255;
                    if (p < outLen) out[p++] = (n >>> 8) & 255;
                    if (p < outLen) out[p++] = n & 255;
                }
                return out;
            }

            // 纯 JS 实现 btoa / atob，严禁跨 JNI 传输含 0x00 / 0x80..0xFF 的 Latin-1 二进制串
            globalThis.btoa = function(str) {
                const s = String(str === undefined ? '' : str);
                const bytes = new Uint8Array(s.length);
                for (let i = 0; i < s.length; i++) {
                    const code = s.charCodeAt(i);
                    if (code > 0xFF) throw new DOMException('The string to be encoded contains characters outside of the Latin1 range.', 'InvalidCharacterError');
                    bytes[i] = code;
                }
                return bytesToB64(bytes);
            };
            globalThis.atob = function(str) {
                const bytes = b64ToBytes(str);
                let out = '';
                const chunk = 4096;
                for (let i = 0; i < bytes.length; i += chunk) {
                    const sub = bytes.subarray(i, i + chunk);
                    let part = '';
                    for (let j = 0; j < sub.length; j++) part += String.fromCharCode(sub[j]);
                    out += part;
                }
                return out;
            };

            globalThis.TextEncoder = class TextEncoder {
                get encoding() { return 'utf-8'; }
                encode(str) { return b64ToBytes(__nativeTextEncodeB64(String(str === undefined ? '' : str))); }
            };
            globalThis.TextDecoder = class TextDecoder {
                constructor(encoding, options) {
                    this.encoding = String(encoding || 'utf-8').toLowerCase();
                    this.fatal = !!(options && options.fatal);
                    this.ignoreBOM = !!(options && options.ignoreBOM);
                }
                decode(input) {
                    if (input === undefined || input === null) return '';
                    const u8 = input instanceof Uint8Array ? input : (ArrayBuffer.isView(input) ? new Uint8Array(input.buffer, input.byteOffset, input.byteLength) : new Uint8Array(input));
                    if (u8.byteLength === 0) return '';
                    return __nativeTextDecodeB64(bytesToB64(u8), this.encoding, this.fatal);
                }
            };

            function safeDecode(s) {
                try { return decodeURIComponent(s.replace(/\+/g, ' ')); } catch (_) { return s.replace(/\+/g, ' '); }
            }
            globalThis.URLSearchParams = class URLSearchParams {
                constructor(init) {
                    this._pairs = [];
                    if (!init) return;
                    if (typeof init === 'string') {
                        const s = init.startsWith('?') ? init.slice(1) : init;
                        if (!s) return;
                        for (const part of s.split('&')) {
                            if (!part) continue;
                            const idx = part.indexOf('=');
                            if (idx >= 0) this._pairs.push([safeDecode(part.slice(0, idx)), safeDecode(part.slice(idx + 1))]);
                            else this._pairs.push([safeDecode(part), '']);
                        }
                    } else if (init instanceof URLSearchParams || typeof init.entries === 'function') {
                        for (const p of init.entries()) this._pairs.push([String(p[0]), String(p[1])]);
                    } else if (Array.isArray(init)) {
                        for (const p of init) if (p && p.length >= 2) this._pairs.push([String(p[0]), String(p[1])]);
                    } else if (typeof init === 'object') {
                        for (const k of Object.keys(init)) this._pairs.push([String(k), String(init[k])]);
                    }
                }
                get size() { return this._pairs.length; }
                append(k, v) { this._pairs.push([String(k), String(v)]); }
                set(k, v) {
                    const key = String(k); let replaced = false; const next = [];
                    for (const p of this._pairs) {
                        if (p[0] === key) { if (!replaced) { next.push([key, String(v)]); replaced = true; } }
                        else next.push(p);
                    }
                    if (!replaced) next.push([key, String(v)]);
                    this._pairs = next;
                }
                get(k) { const f = this._pairs.find(p => p[0] === String(k)); return f ? f[1] : null; }
                getAll(k) { return this._pairs.filter(p => p[0] === String(k)).map(p => p[1]); }
                has(k) { return this._pairs.some(p => p[0] === String(k)); }
                delete(k) { this._pairs = this._pairs.filter(p => p[0] !== String(k)); }
                sort() { this._pairs.sort((a, b) => a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0); }
                forEach(cb, thisArg) { for (const p of this._pairs) cb.call(thisArg, p[1], p[0], this); }
                *entries() { for (const p of this._pairs) yield [p[0], p[1]]; }
                *keys() { for (const p of this._pairs) yield p[0]; }
                *values() { for (const p of this._pairs) yield p[1]; }
                [Symbol.iterator]() { return this.entries(); }
                toString() { return this._pairs.map(p => encodeURIComponent(p[0]) + '=' + encodeURIComponent(p[1])).join('&'); }
            };

            function normalizePath(path) {
                const isAbs = path.startsWith('/');
                const stack = [];
                for (const seg of path.split('/')) {
                    if (!seg || seg === '.') continue;
                    if (seg === '..') { if (stack.length) stack.pop(); } else stack.push(seg);
                }
                let out = (isAbs ? '/' : '') + stack.join('/');
                if (path.endsWith('/') && out !== '/' && !out.endsWith('/')) out += '/';
                return out || '/';
            }
            globalThis.URL = class URL {
                constructor(url, base) {
                    let raw = String(url === undefined ? '' : url);
                    if (base !== undefined && !/^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(raw)) {
                        const b = base instanceof URL ? base : new URL(String(base));
                        if (raw.startsWith('//')) raw = b.protocol + raw;
                        else if (raw.startsWith('#')) raw = b.origin + b.pathname + b.search + raw;
                        else if (raw.startsWith('?')) raw = b.origin + b.pathname + raw;
                        else if (raw.startsWith('/')) raw = b.origin + raw;
                        else raw = b.origin + normalizePath(b.pathname.replace(/[^/]*$/, '') + raw);
                    }
                    const m = raw.match(/^([a-zA-Z][a-zA-Z0-9+.-]*:)\/\/([^/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/);
                    if (!m) throw new TypeError('Invalid URL: ' + raw);
                    this.protocol = m[1].toLowerCase();
                    let authority = m[2] || '';
                    this.username = ''; this.password = '';
                    const at = authority.lastIndexOf('@');
                    if (at >= 0) {
                        const ui = authority.slice(0, at); authority = authority.slice(at + 1);
                        const col = ui.indexOf(':');
                        if (col >= 0) { this.username = ui.slice(0, col); this.password = ui.slice(col + 1); }
                        else this.username = ui;
                    }
                    const pm = authority.match(/^(.*):(\d+)$/);
                    this.hostname = (pm ? pm[1] : authority).toLowerCase();
                    this.port = pm ? pm[2] : '';
                    this.pathname = m[3] ? normalizePath(m[3]) : '/';
                    this._hash = m[5] || '';
                    this._searchParams = new URLSearchParams(m[4] || '');
                }
                get host() { return this.port ? this.hostname + ':' + this.port : this.hostname; }
                get search() { const s = this._searchParams.toString(); return s ? '?' + s : ''; }
                set search(v) { this._searchParams = new URLSearchParams(String(v || '')); }
                get searchParams() { return this._searchParams; }
                get hash() { return this._hash; }
                set hash(v) { const s = String(v || ''); this._hash = s && !s.startsWith('#') ? '#' + s : s; }
                get origin() { return this.protocol + '//' + this.host; }
                get href() {
                    const auth = this.username ? (this.username + (this.password ? ':' + this.password : '') + '@') : '';
                    return this.protocol + '//' + auth + this.host + this.pathname + this.search + this._hash;
                }
                toString() { return this.href; }
                toJSON() { return this.href; }
            };

            globalThis.Headers = class Headers {
                constructor(init) {
                    this._entries = []; this._setCookies = [];
                    if (!init) return;
                    if (Array.isArray(init)) { for (const p of init) if (p && p.length >= 2) this.append(p[0], p[1]); }
                    else if (init instanceof Headers || typeof init.getSetCookie === 'function') {
                        if (typeof init.getSetCookie === 'function') for (const c of init.getSetCookie()) this.append('set-cookie', c);
                        if (typeof init.forEach === 'function') init.forEach((v, k) => { if (String(k).toLowerCase() !== 'set-cookie') this.append(k, v); });
                    } else if (typeof init === 'object') {
                        for (const k of Object.keys(init)) this.append(k, init[k]);
                    }
                }
                append(name, value) {
                    const key = String(name).toLowerCase(); const val = String(value);
                    if (key === 'set-cookie') this._setCookies.push(val);
                    this._entries.push([key, val]);
                }
                set(name, value) {
                    const key = String(name).toLowerCase(); const val = String(value);
                    this._entries = this._entries.filter(p => p[0] !== key);
                    this._entries.push([key, val]);
                    if (key === 'set-cookie') this._setCookies = [val];
                }
                get(name) {
                    const key = String(name).toLowerCase();
                    const vals = this._entries.filter(p => p[0] === key).map(p => p[1]);
                    return vals.length ? vals.join(', ') : null;
                }
                getSetCookie() { return this._setCookies.slice(); }
                has(name) { return this._entries.some(p => p[0] === String(name).toLowerCase()); }
                delete(name) {
                    const key = String(name).toLowerCase();
                    this._entries = this._entries.filter(p => p[0] !== key);
                    if (key === 'set-cookie') this._setCookies = [];
                }
                _rawPairs() { return this._entries.slice(); }
                forEach(cb, thisArg) {
                    const map = new Map();
                    for (const [k, v] of this._entries) map.set(k, map.has(k) ? map.get(k) + ', ' + v : v);
                    for (const [k, v] of map.entries()) cb.call(thisArg, v, k, this);
                }
                *entries() { for (const [k, v] of this._entries) yield [k, v]; }
                *keys() { for (const [k] of this._entries) yield k; }
                *values() { for (const [, v] of this._entries) yield v; }
                [Symbol.iterator]() { return this.entries(); }
            };

            function bufferedBody(response) {
                let owner = null;
                return {
                    get locked() { return owner !== null; },
                    async cancel() { if (owner) throw new TypeError('Body is locked'); response.bodyUsed = true; },
                    getReader() {
                        if (owner) throw new TypeError('Cannot acquire this reader');
                        const reader = {
                            async read() {
                                if (response.bodyUsed) return { done: true, value: undefined };
                                response.bodyUsed = true;
                                const value = response._bodyBytes();
                                return value.length ? { done: false, value } : { done: true, value: undefined };
                            },
                            async cancel() { response.bodyUsed = true; },
                            releaseLock() { if (owner === reader) owner = null; }
                        };
                        owner = reader;
                        return reader;
                    }
                };
            }

            globalThis.Response = class Response {
                constructor(body, init) {
                    const opts = init || {};
                    this.status = opts.status !== undefined ? Number(opts.status) : 200;
                    this.statusText = opts.statusText !== undefined ? String(opts.statusText) : '';
                    this.ok = this.status >= 200 && this.status < 300;
                    this.url = opts.url ? String(opts.url) : '';
                    this.redirected = !!opts.redirected;
                    this.headers = opts.headers instanceof Headers ? opts.headers : new Headers(opts.headers);
                    this._text = body === undefined || body === null ? '' : (typeof body === 'string' ? body : String(body));
                    this._base64 = body == null ? null : (opts._base64 ?? null);
                    this.bodyUsed = false;
                    this.body = body == null ? null : bufferedBody(this);
                }
                _bodyBytes() { return this._base64 !== null ? b64ToBytes(this._base64) : new TextEncoder().encode(this._text); }
                async text() { this.bodyUsed = true; return this._text; }
                async json() { return JSON.parse(await this.text()); }
                async arrayBuffer() { this.bodyUsed = true; return this._bodyBytes().buffer; }
                async bytes() { this.bodyUsed = true; return this._bodyBytes(); }
                clone() {
                    return new Response(this.body ? this._text : null, {
                        status: this.status, statusText: this.statusText, url: this.url,
                        redirected: this.redirected, headers: new Headers(this.headers), _base64: this._base64
                    });
                }
            };

            globalThis.Request = class Request {
                constructor(input, init) {
                    const opts = init || {};
                    if (input instanceof Request) {
                        this.url = input.url;
                        this.method = opts.method || input.method || 'GET';
                        this.headers = new Headers(opts.headers || input.headers);
                        this.body = opts.body !== undefined ? opts.body : input.body;
                        this.redirect = opts.redirect || input.redirect || 'follow';
                        this.signal = opts.signal !== undefined ? opts.signal : input.signal;
                    } else {
                        this.url = String(input);
                        this.method = opts.method || 'GET';
                        this.headers = new Headers(opts.headers);
                        this.body = opts.body;
                        this.redirect = opts.redirect || 'follow';
                        this.signal = opts.signal;
                    }
                }
            };

            const __pendingFetch = new Map();
            let __fetchSeq = 1;
            globalThis.__resolveFetch = function(reqId, jsonStr) {
                const entry = __pendingFetch.get(reqId);
                if (!entry) return;
                __pendingFetch.delete(reqId);
                entry.cleanup();
                const raw = JSON.parse(jsonStr);
                const h = new Headers();
                if (Array.isArray(raw.headerEntries)) for (const p of raw.headerEntries) if (p && p.length >= 2) h.append(p[0], p[1]);
                if (Array.isArray(raw.setCookies) && raw.setCookies.length) h._setCookies = raw.setCookies.slice();
                const noBody = entry.method === 'HEAD' || [204, 205, 304].includes(raw.status);
                entry.resolve(new Response(noBody ? null : raw.text, {
                    status: raw.status, statusText: raw.statusText, url: raw.url,
                    redirected: raw.redirected, headers: h, _base64: raw.base64
                }));
            };
            globalThis.__rejectFetch = function(reqId, errMsg) {
                const entry = __pendingFetch.get(reqId);
                if (!entry) return;
                __pendingFetch.delete(reqId);
                entry.cleanup();
                if (errMsg === '__ABORTED__') entry.reject(new DOMException('The operation was aborted.', 'AbortError'));
                else entry.reject(new Error(errMsg));
            };

            globalThis.fetch = function(input, options) {
                const req = input instanceof Request ? new Request(input, options) : new Request(input, options);
                const opts = { method: req.method, redirect: req.redirect, headerEntries: req.headers._rawPairs() };
                if (req.body !== undefined && req.body !== null) {
                    if (typeof URLSearchParams !== 'undefined' && req.body instanceof URLSearchParams) {
                        opts.body = req.body.toString();
                        if (!req.headers.has('content-type')) opts.headerEntries.push(['content-type', 'application/x-www-form-urlencoded;charset=UTF-8']);
                    } else if (req.body instanceof ArrayBuffer || ArrayBuffer.isView(req.body)) {
                        opts.bodyBase64 = bytesToB64(req.body);
                    } else if (typeof req.body === 'string') {
                        opts.body = req.body;
                    } else {
                        opts.body = JSON.stringify(req.body);
                    }
                }
                const signal = req.signal;
                if (signal && signal.aborted) {
                    return Promise.reject(signal.reason !== undefined ? signal.reason : new DOMException('The operation was aborted.', 'AbortError'));
                }
                const reqId = 'f_' + (__fetchSeq++);
                return new Promise(function(resolve, reject) {
                    let onAbort = null;
                    const cleanup = () => { if (signal && onAbort) signal.removeEventListener('abort', onAbort); };
                    if (signal && typeof signal.addEventListener === 'function') {
                        onAbort = () => {
                            if (!__pendingFetch.has(reqId)) return;
                            __pendingFetch.delete(reqId);
                            __nativeAbortFetch(reqId);
                            cleanup();
                            reject(signal.reason !== undefined ? signal.reason : new DOMException('The operation was aborted.', 'AbortError'));
                        };
                        signal.addEventListener('abort', onAbort, { once: true });
                    }
                    __pendingFetch.set(reqId, { resolve, reject, cleanup, method: req.method.toUpperCase() });
                    __nativeFetch(reqId, req.url, JSON.stringify(opts));
                });
            };
        })();
    """.trimIndent()
}
