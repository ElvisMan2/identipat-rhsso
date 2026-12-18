export interface PersonalData {
  firstName: string;
  paternalLastName: string;
  maternalLastName: string;
  email: string;
  mobilePhone: string;
}

export interface Profile extends PersonalData {
  username: string;
  dni: string;
  role: 'ADMIN' | 'STANDARD';
}

export interface Registration extends PersonalData {
  username: string;
  dni: string;
}

export interface AdminLoginResponse {
  tokenType: 'Bearer';
  accessToken: string;
  expiresAt: string;
}

export interface PasswordUpdate {
  currentPassword: string;
  newPassword: string;
  confirmation: string;
}
