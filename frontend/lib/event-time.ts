const LOCAL_DATE_TIME = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?$/

export function localDateTimeToUtc(value: string): string {
  const parts = LOCAL_DATE_TIME.exec(value)
  if (!parts) return ''

  const [, yearText, monthText, dayText, hourText, minuteText, secondText = '0'] = parts
  const [year, month, day, hour, minute, second] = [
    yearText, monthText, dayText, hourText, minuteText, secondText,
  ].map(Number)
  const localDate = new Date(year, month - 1, day, hour, minute, second)
  if (
    localDate.getFullYear() !== year ||
    localDate.getMonth() !== month - 1 ||
    localDate.getDate() !== day ||
    localDate.getHours() !== hour ||
    localDate.getMinutes() !== minute
  ) return ''

  return new Date(Date.UTC(year, month - 1, day, hour, minute, second) +
    localDate.getTimezoneOffset() * 60_000).toISOString().slice(0, 19)
}

export function localDateTimeToUtcIso(value: string): string {
  const utc = localDateTimeToUtc(value)
  return utc ? `${utc}Z` : ''
}

export function utcDateTimeToLocal(value?: string): string {
  if (!value) return ''
  const date = new Date(value.endsWith('Z') ? value : `${value}Z`)
  if (Number.isNaN(date.getTime())) return ''
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 16)
}

export function localDateTimeInput(date: Date): string {
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 16)
}

export function isUtcSalesWindowValid(startUtc: string, endUtc: string, now = Date.now()): boolean {
  const start = Date.parse(`${startUtc}Z`)
  const end = Date.parse(`${endUtc}Z`)
  return Number.isFinite(start) && Number.isFinite(end) && start <= now && now < end
}
