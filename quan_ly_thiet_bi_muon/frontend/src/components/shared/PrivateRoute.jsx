import React from 'react';
import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { getScopeFromToken, getToken, homeFor } from '../../services/config/session';

const PrivateRoute = ({ role }) => {
  const location = useLocation();
  const scopes = getScopeFromToken(getToken());

  if (!scopes.length) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  if (!scopes.includes(role)) {
    return <Navigate to={homeFor(scopes)} replace />;
  }
  return <Outlet />;
};

export default PrivateRoute;
