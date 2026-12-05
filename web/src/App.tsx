import { createBrowserRouter, RouterProvider } from 'react-router'
import { Layout } from './components/Layout'
import { Explore } from './pages/Explore'
import { Home } from './pages/Home'
import { Mood } from './pages/Mood'
import { Placeholder } from './pages/Placeholder'
import { Title } from './pages/Title'

const router = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { path: '/', element: <Home /> },
      { path: '/explore', element: <Explore /> },
      { path: '/mood', element: <Mood /> },
      { path: '/title/:id', element: <Title /> },
      { path: '/watchlist', element: <Placeholder title="Watchlist" body="Save titles and sync them across devices. Arrives with accounts in Phase 3." /> },
      { path: '/profile', element: <Placeholder title="Profile" body="Preferences, privacy controls and data deletion. Arrives with accounts in Phase 3." /> },
      { path: '*', element: <Placeholder title="Lost the plot" body="This page doesn’t exist." /> },
    ],
  },
])

export default function App() {
  return <RouterProvider router={router} />
}
