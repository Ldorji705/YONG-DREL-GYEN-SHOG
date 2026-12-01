import { z } from 'zod'
import { gatewayRequest, WorkflowError } from '@/lib/api/workflow'

export async function GET(_: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  if (!z.uuid().safeParse(id).success) return new Response(null, { status: 404 })
  try {
    const response = await gatewayRequest(`/api/payments/${id}/payment-qr`, {}, 'USER')
    if (response.headers.get('Content-Type') !== 'image/png') return new Response(null, { status: 502 })
    return new Response(response.body, { headers: {
      'Content-Type': 'image/png',
      'X-Content-Type-Options': 'nosniff',
      'Cache-Control': 'private, no-store',
    } })
  } catch (error) {
    return new Response(null, { status: error instanceof WorkflowError ? error.status : 503 })
  }
}
