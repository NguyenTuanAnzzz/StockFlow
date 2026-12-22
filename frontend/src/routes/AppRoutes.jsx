import { Navigate, Route, Routes } from 'react-router-dom';
import ChangePasswordPage from '../features/auth/ChangePasswordPage.jsx';
import LoginPage from '../features/auth/LoginPage.jsx';
import ProductDetailPage from '../features/catalog/ProductDetailPage.jsx';
import ProductListPage from '../features/catalog/ProductListPage.jsx';
import SupplierDetailPage from '../features/catalog/SupplierDetailPage.jsx';
import SupplierListPage from '../features/catalog/SupplierListPage.jsx';
import HomePage from '../features/home/HomePage.jsx';
import LedgerPage from '../features/inventory/LedgerPage.jsx';
import StockPage from '../features/inventory/StockPage.jsx';
import IssueCreatePage from '../features/issues/IssueCreatePage.jsx';
import IssueDetailPage from '../features/issues/IssueDetailPage.jsx';
import IssueListPage from '../features/issues/IssueListPage.jsx';
import ReceiptCreatePage from '../features/receipts/ReceiptCreatePage.jsx';
import ReceiptDetailPage from '../features/receipts/ReceiptDetailPage.jsx';
import ReceiptListPage from '../features/receipts/ReceiptListPage.jsx';
import TransferCreatePage from '../features/transfers/TransferCreatePage.jsx';
import TransferDetailPage from '../features/transfers/TransferDetailPage.jsx';
import TransferListPage from '../features/transfers/TransferListPage.jsx';
import CreateUserPage from '../features/users/CreateUserPage.jsx';
import UserDetailPage from '../features/users/UserDetailPage.jsx';
import UserListPage from '../features/users/UserListPage.jsx';
import SecurityLogPage from '../features/users/SecurityLogPage.jsx';
import MyWarehousesPage from '../features/warehouses/MyWarehousesPage.jsx';
import WarehouseDetailPage from '../features/warehouses/WarehouseDetailPage.jsx';
import WarehouseListPage from '../features/warehouses/WarehouseListPage.jsx';
import RequireAuth, { CHANGE_PASSWORD_PATH } from './RequireAuth.jsx';
import RequireRole from './RequireRole.jsx';

function adminOnly(page) {
  return (
    <RequireAuth>
      <RequireRole roles={['ADMIN']}>{page}</RequireRole>
    </RequireAuth>
  );
}

// Mọi vai trò xem được; trang tự ẩn thao tác sửa với người không phải Quản lý kho (FR-022).
function signedIn(page) {
  return <RequireAuth>{page}</RequireAuth>;
}

// Chỉ Nhân viên kho lập phiếu (tính năng 3, FR-002).
function staffOnly(page) {
  return (
    <RequireAuth>
      <RequireRole roles={['STAFF']}>{page}</RequireRole>
    </RequireAuth>
  );
}

// T036, T043, T050–T052, T058: chưa đăng nhập → /login; phải đổi mật khẩu → /change-password;
// trang quản trị tài khoản chỉ dành cho Admin.
export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        path={CHANGE_PASSWORD_PATH}
        element={
          <RequireAuth>
            <ChangePasswordPage />
          </RequireAuth>
        }
      />
      <Route
        path="/"
        element={
          <RequireAuth>
            <HomePage />
          </RequireAuth>
        }
      />
      <Route path="/admin/users" element={adminOnly(<UserListPage />)} />
      <Route path="/admin/users/new" element={adminOnly(<CreateUserPage />)} />
      <Route path="/admin/users/:id" element={adminOnly(<UserDetailPage />)} />
      <Route path="/admin/security-events" element={adminOnly(<SecurityLogPage />)} />
      <Route path="/admin/warehouses" element={adminOnly(<WarehouseListPage />)} />
      <Route path="/admin/warehouses/:id" element={adminOnly(<WarehouseDetailPage />)} />
      <Route
        path="/my-warehouses"
        element={
          <RequireAuth>
            <RequireRole roles={['MANAGER', 'STAFF']}>
              <MyWarehousesPage />
            </RequireRole>
          </RequireAuth>
        }
      />
      <Route path="/receipts" element={signedIn(<ReceiptListPage />)} />
      <Route path="/receipts/new" element={staffOnly(<ReceiptCreatePage />)} />
      <Route path="/receipts/:id" element={signedIn(<ReceiptDetailPage />)} />
      <Route path="/issues" element={signedIn(<IssueListPage />)} />
      <Route path="/issues/new" element={staffOnly(<IssueCreatePage />)} />
      <Route path="/issues/:id" element={signedIn(<IssueDetailPage />)} />
      <Route path="/transfers" element={signedIn(<TransferListPage />)} />
      <Route path="/transfers/new" element={staffOnly(<TransferCreatePage />)} />
      <Route path="/transfers/:id" element={signedIn(<TransferDetailPage />)} />
      <Route path="/stock" element={signedIn(<StockPage />)} />
      <Route path="/stock/:warehouseId/:skuId" element={signedIn(<LedgerPage />)} />
      <Route path="/catalog/products" element={signedIn(<ProductListPage />)} />
      <Route path="/catalog/products/:id" element={signedIn(<ProductDetailPage />)} />
      <Route path="/catalog/suppliers" element={signedIn(<SupplierListPage />)} />
      <Route path="/catalog/suppliers/:id" element={signedIn(<SupplierDetailPage />)} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
