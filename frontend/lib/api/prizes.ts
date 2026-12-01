import { z } from 'zod'
import { gateway } from './workflow'

const prize = z.object({ id: z.uuid(), name: z.string(), description: z.string().nullable(), value: z.number() })

export async function prizeDetails(ids: string[]) {
  const unique = [...new Set(ids)].filter(id => z.uuid().safeParse(id).success).slice(0, 12)
  const records = await Promise.all(unique.map(async id => {
    try {
      return prize.parse(await gateway(`/api/prizes/${id}`))
    } catch {
      return null
    }
  }))
  return new Map(records.flatMap(record => record ? [[record.id, record] as const] : []))
}
