import { useMutation } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router-dom'
import { Button, Card, ErrorBox } from '../components/ui'
import { api } from '../lib'

export default function VerifyEmail() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const verification = useMutation({ mutationFn: () => api('/auth/verify', { body: { token } }) })

  return (
    <Card className="mx-auto max-w-sm text-center">
      <h1 className="mb-2 text-xl font-semibold">Email verification</h1>
      {!token ? <p className="text-sm text-slate-600">This link is missing its token.</p>
        : verification.isSuccess ? <p role="status" className="text-sm text-emerald-700">Your Gmail address is verified.</p>
        : <>
          <p className="mb-3 text-sm text-slate-600">Confirm your Gmail address to activate your ParcelShare account.</p>
          <ErrorBox error={verification.error} />
          <Button disabled={verification.isPending} onClick={() => verification.mutate()}>
            {verification.isPending ? 'Verifying…' : 'Confirm email'}
          </Button>
        </>}
      <p className="mt-4"><Link className="text-indigo-600 hover:underline" to="/login">Go to log in</Link></p>
    </Card>
  )
}
