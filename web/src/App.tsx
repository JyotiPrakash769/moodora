import { createBrowserRouter, RouterProvider } from 'react-router'
import { Layout } from './components/Layout'
import { RouteError } from './components/RouteError'
import { Discover } from './pages/Discover'
import { Explore } from './pages/Explore'
import { Home } from './pages/Home'
import { Mood } from './pages/Mood'
import { Placeholder } from './pages/Placeholder'
import { Profile } from './pages/Profile'
import { SignIn } from './pages/SignIn'
import { Title } from './pages/Title'
import { Watchlist } from './pages/Watchlist'

const router = createBrowserRouter([
  {
    element: <Layout />,
    errorElement: <RouteError />,
    children: [
      { path: '/', element: <Home /> },
      { path: '/discover', element: <Discover /> },
      { path: '/explore', element: <Explore /> },
      { path: '/mood', element: <Mood /> },
      { path: '/title/:id', element: <Title /> },
      { path: '/watchlist', element: <Watchlist /> },
      { path: '/profile', element: <Profile /> },
      { path: '/signin', element: <SignIn /> },
      { path: '*', element: <Placeholder title="Lost the plot" body="This page doesn’t exist." /> },
    ],
  },
])

export default function App() {
  return <RouterProvider router={router} />
}
