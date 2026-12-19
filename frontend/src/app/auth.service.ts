import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';
import { PasswordUpdate, PersonalData, Profile, Registration } from './models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  readonly profile = signal<Profile | null>(null);
  readonly notice = signal('');

  register(body: Registration): Observable<Profile> {
    return this.withCsrf((headers) => this.http.post<Profile>('/api/auth/register', body, { headers }));
  }

  loginAdmin(username: string, password: string): Observable<{ expiresAt: string }> {
    return this.withCsrf((headers) =>
      this.http.post<{ expiresAt: string }>('/api/auth/admin/login', { username, password }, { headers })
    ).pipe(tap(() => this.clearIdentity()));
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
    return this.withCsrf((headers) =>
      this.http.put<Profile>('/api/profile', body, { headers }).pipe(
        tap((profile) => this.profile.set(profile))
      )
    );
  }

  changePassword(body: PasswordUpdate): Observable<void> {
    return this.withCsrf((headers) =>
      this.http.put<void>('/api/admin/profile/password', body, { headers })
    ).pipe(
      tap(() => this.clearIdentity())
    );
  }

  logout(): Observable<void> {
    const request = this.profile()?.role === 'ADMIN'
      ? this.withCsrf((headers) => this.http.post<void>('/api/auth/admin/logout', {}, { headers }))
      : this.withCsrf((headers) =>
          this.http.post<void>('/api/auth/standard/logout', {}, { headers })
        );
    return request.pipe(tap(() => this.clearIdentity()));
  }

  clearIdentity(): void {
    this.profile.set(null);
  }

  private withCsrf<T>(send: (headers: Record<string, string>) => Observable<T>): Observable<T> {
    return this.http.get<{ token: string; headerName: string }>('/api/auth/csrf').pipe(
      switchMap((csrf) => send({ [csrf.headerName]: csrf.token }))
    );
  }
}
