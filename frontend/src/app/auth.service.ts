import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';
import { AdminLoginResponse, PasswordUpdate, PersonalData, Profile, Registration } from './models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly tokenKey = 'identipat.poc.adminToken';
  readonly token = signal(sessionStorage.getItem(this.tokenKey) ?? '');
  readonly profile = signal<Profile | null>(null);
  readonly notice = signal('');

  register(body: Registration): Observable<Profile> {
    return this.withCsrf((headers) => this.http.post<Profile>('/api/auth/register', body, { headers }));
  }

  loginAdmin(username: string, password: string): Observable<AdminLoginResponse> {
    return this.http.post<AdminLoginResponse>('/api/auth/admin/login', { username, password }).pipe(
      tap((result) => {
        this.clearIdentity();
        this.token.set(result.accessToken);
        sessionStorage.setItem(this.tokenKey, result.accessToken);
      })
    );
  }

  loginStandard(dni: string): Observable<{ expiresAt: string }> {
    return this.withCsrf((headers) =>
      this.http.post<{ expiresAt: string }>('/api/auth/standard/login', { dni }, { headers })
    ).pipe(tap(() => this.clearIdentity()));
  }

  loadProfile(): Observable<Profile> {
    return this.http.get<Profile>('/api/profile').pipe(tap((profile) => this.profile.set(profile)));
  }

  updateProfile(body: PersonalData): Observable<Profile> {
    const send = (headers: Record<string, string>) =>
      this.http.put<Profile>('/api/profile', body, { headers }).pipe(
        tap((profile) => this.profile.set(profile))
      );
    return this.token() ? send({}) : this.withCsrf(send);
  }

  changePassword(body: PasswordUpdate): Observable<void> {
    return this.http.put<void>('/api/admin/profile/password', body).pipe(
      tap(() => this.clearIdentity())
    );
  }

  logout(): Observable<void> {
    const request = this.token()
      ? this.http.post<void>('/api/auth/admin/logout', {})
      : this.withCsrf((headers) =>
          this.http.post<void>('/api/auth/standard/logout', {}, { headers })
        );
    return request.pipe(tap(() => this.clearIdentity()));
  }

  clearIdentity(): void {
    this.token.set('');
    this.profile.set(null);
    sessionStorage.removeItem(this.tokenKey);
  }

  private withCsrf<T>(send: (headers: Record<string, string>) => Observable<T>): Observable<T> {
    return this.http.get<{ token: string; headerName: string }>('/api/auth/csrf').pipe(
      switchMap((csrf) => send({ [csrf.headerName]: csrf.token }))
    );
  }
}
