import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
// Kiểu dùng chung nạp trước App để CSS riêng của từng trang ghi đè được
import './shared/styles/tokens.css';
import './shared/styles/ui.css';
import App from './App.jsx';

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
