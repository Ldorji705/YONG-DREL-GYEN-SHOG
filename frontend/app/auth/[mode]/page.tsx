import { notFound, redirect } from 'next/navigation'

export default async function LegacyAuthPage({ params }: { params: Promise<{ mode: string }> }) {
  const { mode } = await params
  if (mode !== 'login' && mode !== 'register') notFound()
  redirect(`/${mode}`)
}
