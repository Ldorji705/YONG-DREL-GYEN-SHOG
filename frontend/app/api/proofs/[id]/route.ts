import { z } from 'zod'
import { readSession } from '@/lib/auth/current-session'
import { gatewayRequest, WorkflowError } from '@/lib/api/workflow'

export async function GET(_: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) return new Response(null, { status: 404 })
  if (!await readSession()) return new Response(null, { status: 401 })
  try {
    const response = await gatewayRequest(`/api/payment-proofs/${id}/download`)
    return new Response(response.body, { headers: {
      'Content-Type': 'application/octet-stream',
      'Content-Disposition': 'attachment; filename="payment-proof"',
      'X-Content-Type-Options': 'nosniff',
      'Cache-Control': 'private, no-store',
    } })
  } catch (error) {
    return new Response(null, { status: error instanceof WorkflowError ? error.status : 503 })
  }
}
