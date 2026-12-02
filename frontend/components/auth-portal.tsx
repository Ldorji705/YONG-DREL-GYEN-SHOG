'use client'

import Link from 'next/link'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { ArrowLeft, ArrowRight, Eye, EyeOff, LockKeyhole, Mail, ShieldCheck, Ticket, UserRound } from 'lucide-react'
import { campusImage } from '@/lib/events'

const loginSchema = z.object({ email: z.email('Enter a valid email address.'), password: z.string().min(1, 'Enter your password.') })
const registerSchema = z.object({ fullName: z.string().min(2, 'Enter your full name.'), email: z.email('Enter a valid email address.'), password: z.string().min(12, 'Use at least 12 characters.').refine(value => new TextEncoder().encode(value).length <= 72, 'Use at most 72 UTF-8 bytes.'), confirmPassword: z.string().min(1, 'Confirm your password.'), terms: z.boolean().refine(Boolean, 'Please accept the terms to continue.') }).refine(values => values.password === values.confirmPassword, { path: ['confirmPassword'], message: 'Passwords do not match.' })
const organizerFields = {
  organizationName: { label: 'Organization name', max: 150 },
  organizationType: { label: 'Organization type', max: 80 },
  contactNumber: { label: 'Contact number', max: 32 },
} as const
type OrganizerField = keyof typeof organizerFields
const organizerRegisterSchema = registerSchema.safeExtend({
  organizationName: z.string().trim().min(1, 'Enter the organization name.').max(150),
  organizationType: z.string().trim().min(1, 'Enter the organization type.').max(80),
  contactNumber: z.string().trim().regex(/^[+0-9() -]{5,32}$/, 'Enter a valid contact number.'),
})

type LoginValues = z.infer<typeof loginSchema>
type RegisterValues = z.infer<typeof registerSchema> & Partial<Record<OrganizerField, string>>

export function AuthPortal({ mode, registered = false, organizer = false, returnTo }: { mode: 'login' | 'register'; registered?: boolean; organizer?: boolean; returnTo?: string }) {
  const isRegister = mode === 'register'
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirm, setShowConfirm] = useState(false)
  const [notice, setNotice] = useState(registered ? (organizer ? 'Application submitted. Your status is Pending Review. Sign in to check for a decision.' : 'Account created. Sign in to continue.') : '')
  const login = useForm<LoginValues>({ resolver: zodResolver(loginSchema) })
  const register = useForm<RegisterValues>({ resolver: zodResolver(organizer ? organizerRegisterSchema : registerSchema) })
  async function submit(values: LoginValues | RegisterValues) {
    const { email, password } = values
    const action = organizer ? isRegister ? 'organizer-applications' : 'organizer-login' : mode
    const body = organizer && 'fullName' in values
      ? { email, password, fullName: values.fullName, terms: values.terms,
          ...Object.fromEntries(Object.keys(organizerFields).map(key => [key, values[key as OrganizerField]])) }
      : isRegister && 'fullName' in values ? { email, password, fullName: values.fullName } : { email, password }
    setNotice('')
    try {
      const loginUrl = '/api/auth/' + action + (returnTo ? `?returnTo=${encodeURIComponent(returnTo)}` : '')
      const response = await fetch(loginUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      })
      const result = await response.json()
      if (!response.ok) {
        setNotice(result.message ?? 'Authentication failed. Please try again.')
        return
      }
      window.location.replace(result.redirectTo)
    } catch {
      setNotice('Authentication is temporarily unavailable. Please try again.')
    }
  }

  const submitLogin = login.handleSubmit(submit)
  const submitRegister = register.handleSubmit(submit)
  const loading = isRegister ? register.formState.isSubmitting : login.formState.isSubmitting

  return <main className="auth-page" style={{ backgroundImage: `linear-gradient(110deg, rgba(7,22,37,.83), rgba(8,27,46,.46) 56%, rgba(7,22,37,.70)), url('${campusImage}')` }}><div className="auth-nav"><Link href="/" className="auth-brand"><span className="auth-brand-mark"><Ticket size={19}/></span><span><strong>Yongdrel Gyenshog</strong><small>CST Digital Lottery</small></span></Link><Link href="/" className="auth-back"><ArrowLeft size={15}/> Back to home</Link></div><div className="auth-layout"><aside className="auth-story"><div className="story-label"><span/> COLLEGE OF SCIENCE AND TECHNOLOGY</div><h1>{isRegister ? <>Be part of<br/>the <em>moment.</em></> : <>Welcome<br/><em>back.</em></>}</h1><p>{isRegister ? 'Create your account to explore campus lotteries and keep every confirmed ticket close.' : 'Sign in to explore campus events, manage your tickets, and follow every draw.'}</p><div className="story-assurance"><ShieldCheck size={17}/><span>Made for the CST community</span></div></aside><section className="auth-card" aria-labelledby="auth-title"><div className="auth-card-heading"><div className="auth-card-mark"><LockKeyhole size={20}/></div><div><p className="auth-kicker">CST DIGITAL LOTTERY</p><h2 id="auth-title">{organizer ? (isRegister ? 'Become an Organizer' : 'Welcome Back, Organizer') : isRegister ? 'Create your account' : 'Welcome back'}</h2><p className="auth-subtitle">{organizer ? (isRegister ? 'Register your organization to create and manage lottery events.' : 'Sign in to manage your lottery events.') : isRegister ? 'Join the Yongdrel Gyenshog community.' : 'Sign in to continue to Yongdrel Gyenshog.'}</p></div></div>
      <nav className="auth-switch auth-portals" aria-label={isRegister ? 'Registration portals' : 'Login portals'}>
        <Link href={`/${mode}`} aria-current={organizer ? undefined : 'page'}>Student {isRegister ? 'Registration' : 'Login'}</Link>
        <Link href={`/organizer/${mode}`} aria-current={organizer ? 'page' : undefined}>Organizer {isRegister ? 'Registration' : 'Login'}</Link>
      </nav>
      <form className="auth-form" onSubmit={isRegister ? submitRegister : submitLogin} noValidate>
      {isRegister && <div className="form-field"><label htmlFor="fullName">Full name</label><div className="input-with-icon"><UserRound size={17}/><input id="fullName" autoComplete="name" placeholder="Your full name" aria-invalid={Boolean(register.formState.errors.fullName)} {...register.register('fullName')}/></div>{register.formState.errors.fullName && <span className="field-error">{register.formState.errors.fullName.message}</span>}</div>}
      <div className="form-field"><label htmlFor="email">Email address</label><div className="input-with-icon"><Mail size={17}/><input data-cy="email-input" id="email" type="email" autoComplete="email" placeholder="name@example.com" aria-invalid={Boolean((isRegister ? register.formState.errors.email : login.formState.errors.email))} {...(isRegister ? register.register('email') : login.register('email'))}/></div>{(isRegister ? register.formState.errors.email : login.formState.errors.email) && <span className="field-error" data-cy="email-error">{(isRegister ? register.formState.errors.email : login.formState.errors.email)?.message}</span>}</div>
      <div className="form-field"><label htmlFor="password">Password</label><div className="input-with-icon"><LockKeyhole size={17}/><input data-cy="password-input" id="password" type={showPassword ? 'text' : 'password'} autoComplete={isRegister ? 'new-password' : 'current-password'} placeholder={isRegister ? 'At least 12 characters' : 'Enter your password'} aria-invalid={Boolean(isRegister ? register.formState.errors.password : login.formState.errors.password)} {...(isRegister ? register.register('password') : login.register('password'))}/><button className="password-toggle" type="button" onClick={() => setShowPassword(!showPassword)} aria-label={showPassword ? 'Hide password' : 'Show password'}>{showPassword ? <EyeOff size={17}/> : <Eye size={17}/>}</button></div>{(isRegister ? register.formState.errors.password : login.formState.errors.password) && <span className="field-error" data-cy="password-error">{(isRegister ? register.formState.errors.password : login.formState.errors.password)?.message}</span>}{isRegister && <span className="field-hint">Use at least 12 characters and at most 72 UTF-8 bytes.</span>}</div>
      {isRegister && <div className="form-field"><label htmlFor="confirmPassword">Confirm password</label><div className="input-with-icon"><LockKeyhole size={17}/><input id="confirmPassword" type={showConfirm ? 'text' : 'password'} autoComplete="new-password" placeholder="Enter your password again" aria-invalid={Boolean(register.formState.errors.confirmPassword)} {...register.register('confirmPassword')}/><button className="password-toggle" type="button" onClick={() => setShowConfirm(!showConfirm)} aria-label={showConfirm ? 'Hide confirmation password' : 'Show confirmation password'}>{showConfirm ? <EyeOff size={17}/> : <Eye size={17}/>}</button></div>{register.formState.errors.confirmPassword && <span className="field-error">{register.formState.errors.confirmPassword.message}</span>}</div>}
      {organizer && isRegister && (Object.keys(organizerFields) as OrganizerField[]).map(name => {
        const field = organizerFields[name]
        const error = register.formState.errors[name]
        return <div key={name} className="form-field">
          <label htmlFor={name}>{field.label}</label>
          <div className="input-with-icon">
            <input id={name} type={name === 'contactNumber' ? 'tel' : 'text'} maxLength={field.max} aria-invalid={Boolean(error)} {...register.register(name)}/>
          </div>
          {error && <span className="field-error">{error.message}</span>}
        </div>
      })}
      {isRegister && <label className="terms-row"><input type="checkbox" {...register.register('terms')}/> <span>I agree to the Terms of Service and Privacy Policy.</span></label>}{isRegister && register.formState.errors.terms && <span className="field-error terms-error">{register.formState.errors.terms.message}</span>}
      {notice && <div className="auth-notice" role="status" data-cy="auth-notice">{notice}</div>}
      <button className="auth-submit" data-cy="auth-submit" type="submit" disabled={loading} aria-busy={loading}>{loading ? (isRegister ? 'Creating account…' : 'Signing in…') : isRegister ? organizer ? 'Create Organizer Account' : 'Create account' : 'Sign in'} <ArrowRight size={17}/></button>
    </form><p className="auth-switch">{isRegister ? 'Already have an account?' : "Don’t have an account?"} <Link href={(organizer ? '/organizer' : '') + (isRegister ? '/login' : '/register')}>{isRegister ? 'Sign in' : organizer ? 'Create Organizer Account' : 'Create account'}</Link></p><div className="auth-security"><ShieldCheck size={15}/> Your account details are handled securely.</div></section></div><div className="auth-bottom"><span>ROYAL UNIVERSITY OF BHUTAN</span><span>PHUENTSHOLING, BHUTAN</span></div></main>
}
