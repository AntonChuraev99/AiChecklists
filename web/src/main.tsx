import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { RouterProvider } from '@tanstack/react-router';
import './styles/app.css';
import { createStore } from './data/createStore';
import { createAppRouter } from './app/router';
import { LocaleProvider } from './app/providers/LocaleProvider';
import { StoreProvider } from './app/providers/StoreProvider';
import { ThemeProvider } from './app/providers/ThemeProvider';

// The store is created once, before the router owns the URL (the mock reads `?mock=` here).
const store = createStore();
const router = createAppRouter();

const rootElement = document.getElementById('root');
if (!rootElement) throw new Error('#root is missing from index.html');

createRoot(rootElement).render(
  <StrictMode>
    <ThemeProvider>
      <LocaleProvider>
        <StoreProvider store={store}>
          <RouterProvider router={router} />
        </StoreProvider>
      </LocaleProvider>
    </ThemeProvider>
  </StrictMode>,
);
