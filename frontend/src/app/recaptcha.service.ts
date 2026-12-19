import { DOCUMENT } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, from, map, shareReplay, switchMap } from 'rxjs';

interface PublicConfig {
  recaptchaSiteKey: string;
}

interface GoogleRecaptcha {
  ready(callback: () => void): void;
  execute(siteKey: string, options: { action: string }): Promise<string>;
}

interface RecaptchaWindow extends Window {
  grecaptcha?: GoogleRecaptcha;
}

@Injectable({ providedIn: 'root' })
export class RecaptchaService {
  private readonly http = inject(HttpClient);
  private readonly document = inject(DOCUMENT);
  private siteKey$: Observable<string> | null = null;
  private apiPromise: Promise<GoogleRecaptcha> | null = null;

  execute(action: string): Observable<string> {
    return this.siteKey().pipe(
      switchMap((siteKey) => from(this.loadApi(siteKey)).pipe(map((api) => ({ api, siteKey })))),
      switchMap(({ api, siteKey }) => from(new Promise<string>((resolve, reject) => {
        api.ready(() => {
          Promise.resolve().then(() => api.execute(siteKey, { action })).then(resolve, reject);
        });
      })))
    );
  }

  private siteKey(): Observable<string> {
    if (!this.siteKey$) {
      this.siteKey$ = this.http.get<PublicConfig>('/api/public/auth/config').pipe(
        map((config) => {
          if (!config.recaptchaSiteKey?.trim()) {
            throw new Error('La clave publica de reCAPTCHA no esta configurada.');
          }
          return config.recaptchaSiteKey;
        }),
        shareReplay({ bufferSize: 1, refCount: false })
      );
    }
    return this.siteKey$;
  }

  private loadApi(siteKey: string): Promise<GoogleRecaptcha> {
    const windowRef = this.document.defaultView as RecaptchaWindow | null;
    if (!windowRef) {
      return Promise.reject(new Error('Google reCAPTCHA requiere un navegador.'));
    }
    if (windowRef.grecaptcha) {
      return Promise.resolve(windowRef.grecaptcha);
    }
    if (!this.apiPromise) {
      this.apiPromise = new Promise<GoogleRecaptcha>((resolve, reject) => {
        const script = this.document.createElement('script');
        script.src = `https://www.google.com/recaptcha/api.js?render=${encodeURIComponent(siteKey)}`;
        script.async = true;
        script.defer = true;
        script.onload = () => {
          if (windowRef.grecaptcha) {
            resolve(windowRef.grecaptcha);
          } else {
            reject(new Error('La API de Google reCAPTCHA no quedo disponible.'));
          }
        };
        script.onerror = () => reject(new Error('No se pudo cargar Google reCAPTCHA.'));
        this.document.head.appendChild(script);
      }).catch((error: unknown) => {
        this.apiPromise = null;
        throw error;
      });
    }
    return this.apiPromise;
  }
}
