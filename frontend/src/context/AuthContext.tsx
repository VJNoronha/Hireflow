import React, { createContext, useContext, useState, useEffect } from 'react';
import api from '../api';
import { LoginRequest, RegisterRequest } from '../types'; // We'll create types next

interface User {
  id: string;
  email: string;
  role: 'ADMIN' | 'RECRUITER' | 'CANDIDATE';
}

interface AuthContextType {
  user: User | null;
  loading: boolean;
  login: (credentials: LoginRequest) => Promise<void>;
  register: (details: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    // Restore session from localStorage
    const token = localStorage.getItem('accessToken');
    const email = localStorage.getItem('userEmail');
    const role = localStorage.getItem('userRole') as any;
    const id = localStorage.getItem('userId');

    if (token && email && role && id) {
      setUser({ id, email, role });
    }
    setLoading(false);
  }, []);

  const login = async (credentials: LoginRequest) => {
    const response = await api.post('/auth/login', credentials);
    const { accessToken, refreshToken, email, role, userId } = response.data;
    
    localStorage.setItem('accessToken', accessToken);
    localStorage.setItem('refreshToken', refreshToken);
    localStorage.setItem('userEmail', email);
    localStorage.setItem('userRole', role);
    localStorage.setItem('userId', userId);
    
    setUser({ id: userId, email, role });
  };

  const register = async (details: RegisterRequest) => {
    const response = await api.post('/auth/register', details);
    const { accessToken, refreshToken, email, role, userId } = response.data;
    
    localStorage.setItem('accessToken', accessToken);
    localStorage.setItem('refreshToken', refreshToken);
    localStorage.setItem('userEmail', email);
    localStorage.setItem('userRole', role);
    localStorage.setItem('userId', userId);
    
    setUser({ id: userId, email, role });
  };

  const logout = async () => {
    try {
      await api.post('/auth/logout');
    } catch (e) {
      // Ignored if session is already expired
    } finally {
      localStorage.clear();
      setUser(null);
    }
  };

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (context === undefined) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
