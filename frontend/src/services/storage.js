// A browser that blocks site data throws on any storage access: read it as nothing saved.
export function stored(key) {
  try { return localStorage.getItem(key); } catch { return null; }
}
