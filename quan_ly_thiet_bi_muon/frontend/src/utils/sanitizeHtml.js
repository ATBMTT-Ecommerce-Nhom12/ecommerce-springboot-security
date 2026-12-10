import DOMPurify from 'dompurify';

const SAFE_CHAT_CONFIG = {
  ALLOWED_TAGS: [
    'p',
    'br',
    'strong',
    'b',
    'em',
    'i',
    'ul',
    'ol',
    'li',
    'code',
    'pre',
    'blockquote',
    'h1',
    'h2',
    'h3',
    'h4',
    'h5',
    'h6',
    'a',
    'span',
  ],
  ALLOWED_ATTR: ['href', 'target', 'rel'],
  ALLOW_DATA_ATTR: false,
  FORBID_TAGS: [
    'script',
    'style',
    'iframe',
    'object',
    'embed',
    'img',
    'svg',
    'math',
    'form',
    'input',
    'button',
    'link',
    'meta',
    'base',
  ],
  FORBID_ATTR: [
    'onerror',
    'onload',
    'onclick',
    'onmouseover',
    'onfocus',
    'onblur',
    'style',
    'srcdoc',
  ],
};

// Enforce safe links on DOMPurify output (defense-in-depth against javascript: / tabnabbing)
DOMPurify.addHook('afterSanitizeAttributes', (node) => {
  if (node.tagName === 'A') {
    const href = node.getAttribute('href') || '';
    if (!isSafeUrl(href)) {
      node.removeAttribute('href');
    } else {
      node.setAttribute('target', '_blank');
      node.setAttribute('rel', 'noopener noreferrer');
    }
  }
});

/**
 * Validates URLs before binding to <img src> or <a href>.
 * Allows http:, https:, safe single-slash relative paths, and blob: preview URLs when opted-in.
 */
export function isSafeUrl(url, { allowBlob = false } = {}) {
  if (typeof url !== 'string') return false;
  const trimmed = url.replace(/[\u0000-\u001F\u007F]/g, '').trim();
  if (!trimmed) return false;

  const lower = trimmed.replace(/\s+/g, '').toLowerCase();
  if (
    lower.startsWith('javascript:') ||
    lower.startsWith('vbscript:') ||
    lower.startsWith('data:')
  ) {
    return false;
  }
  if (lower.startsWith('http://') || lower.startsWith('https://')) {
    return true;
  }
  if (allowBlob && lower.startsWith('blob:')) {
    return true;
  }
  if (trimmed.startsWith('/') && !trimmed.startsWith('//')) {
    return true;
  }
  return false;
}

/**
 * Returns a sanitized URL or fallback if dangerous (e.g. javascript:alert(1)).
 */
export function sanitizeSafeUrl(url, fallback = '', options = {}) {
  if (!isSafeUrl(url, options)) {
    return fallback;
  }
  return url.trim();
}

/**
 * Sanitizes HTML rendered inside ChatBotWidget using DOMPurify allowlist.
 */
export function sanitizeChatHtml(dirtyHtml) {
  if (typeof dirtyHtml !== 'string' || !dirtyHtml.trim()) {
    return '';
  }
  return DOMPurify.sanitize(dirtyHtml, SAFE_CHAT_CONFIG);
}

/**
 * Strips raw HTML tags and dangerous schemes from plain-text inputs prior to submission.
 */
export function sanitizePlainInput(text, maxLength = 1000) {
  if (typeof text !== 'string') return '';
  const cleaned = text
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, '')
    .replace(/<\s*(script|style|iframe|object|embed|svg)[^>]*>[\s\S]*?<\s*\/\s*\1\s*>/gi, ' ')
    .replace(/<[^>]*>/g, ' ')
    .replace(/\bon[a-z]+\s*=/gi, '')
    .replace(/(javascript|vbscript)\s*:/gi, '')
    .replace(/[<>]/g, '')
    .replace(/\s{2,}/g, ' ')
    .trim();
  return cleaned.slice(0, maxLength);
}
