import { Outlet, createRootRoute } from '@tanstack/react-router';

export const Route = createRootRoute({
  component: RootLayout,
});

function RootLayout() {
  return (
    <div className="app">
      <header>
        <h1>TODO</h1>
      </header>
      <main>
        <Outlet />
      </main>
    </div>
  );
}
