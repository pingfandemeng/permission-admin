/**
 * 时间格式化工具：后端已统一返回 yyyy-MM-dd HH:mm:ss，
 * 这里仅做兜底（把 ISO 的 "T" 替换成空格、去掉毫秒/时区），避免页面出现 2026-12-17T09:13:59。
 */
export function formatDateTime(val) {
  if (!val) return '-'
  const s = String(val).trim()
  if (!s) return '-'
  // 已是 yyyy-MM-dd HH:mm:ss
  if (/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}(:\d{2})?$/.test(s)) return s
  // ISO 格式：2026-12-17T09:13:59 / 2026-12-17T09:13:59.123 / 带Z
  const m = s.match(/^(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2}:\d{2})/)
  if (m) return `${m[1]} ${m[2]}`
  return s.replace('T', ' ')
}
