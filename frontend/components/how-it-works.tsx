import { ArrowRight, Check, CircleDollarSign, Compass, Ticket, Trophy, Users } from 'lucide-react'

const steps = [
  { icon: Users, title: 'Create an account', text: 'Sign in with your student account to get started.' },
  { icon: Compass, title: 'Explore events', text: 'Find a lottery hosted by a CST community organizer.' },
  { icon: Ticket, title: 'Reserve a ticket', text: 'Choose your quantity and create a reservation.' },
  { icon: CircleDollarSign, title: 'Submit payment proof', text: 'Follow organizer instructions and upload your proof.' },
  { icon: Check, title: 'Receive your ticket', text: 'Once approved, your digital ticket is ready.' },
  { icon: Trophy, title: 'See the results', text: 'Follow the published draw and check your ticket.' },
]

export function HowItWorksSection({ exploreHref }: { exploreHref: string }) {
  return <section id="how-it-works" className="how-section"><div className="section how-inner"><div className="how-intro"><div className="section-kicker">SIMPLE BY DESIGN</div><h2>From first click<br/>to final draw.</h2><p>Every step is clear, so you can focus on the experience — not the process.</p><a href={exploreHref} className="text-link">Find an event <ArrowRight size={17}/></a></div><div className="steps-grid">{steps.map((step, i) => <div className="step-card" key={step.title}><div className="step-top"><span className="step-icon"><step.icon size={19}/></span><span className="step-number">0{i + 1}</span></div><h3>{step.title}</h3><p>{step.text}</p>{i < steps.length - 1 && <span className="step-connector"/>}</div>)}</div></div></section>
}
