export function LogoutForm() {
  return <form method="post" action="/api/auth/logout"><button className="nav-register" type="submit">Log out</button></form>
}
