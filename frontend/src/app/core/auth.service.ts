import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpBackend, HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, firstValueFrom, map, tap } from 'rxjs';
import { TokenResponse, User } from './models';

/**
 * Сессия пользователя. Access-токен хранится только в памяти (недоступен после закрытия вкладки),
 * refresh-токен — в sessionStorage, чтобы пережить перезагрузку страницы. Так снижается риск кражи
 * долгоживущих токенов по сравнению с localStorage.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private static readonly REFRESH_KEY = 'bf.refresh';
  // запросы аутентификации идут в обход интерцептора, чтобы избежать рекурсии при обновлении токена
  private readonly raw = new HttpClient(inject(HttpBackend));
  private readonly router = inject(Router);

  private readonly accessToken = signal<string | null>(null);
  readonly user = signal<User | null>(null);
  readonly isLoggedIn = computed(() => this.user() !== null);
  private refreshing: Promise<boolean> | null = null;

  get token(): string | null {
    return this.accessToken();
  }

  login(username: string, password: string): Observable<User> {
    return this.raw.post<TokenResponse>('/api/auth/login', { username, password }).pipe(
      tap(r => this.apply(r)),
      map(r => r.user)
    );
  }

  /** Обновление access-токена (одновременные запросы ждут один общий refresh). */
  refresh(): Promise<boolean> {
    const rt = sessionStorage.getItem(AuthService.REFRESH_KEY);
    if (!rt) {
      return Promise.resolve(false);
    }
    if (!this.refreshing) {
      this.refreshing = firstValueFrom(this.raw.post<TokenResponse>('/api/auth/refresh', { refreshToken: rt }))
        .then(r => { this.apply(r); return true; })
        .catch(() => { this.clear(); return false; })
        .finally(() => { this.refreshing = null; });
    }
    return this.refreshing;
  }

  restore(): Promise<boolean> {
    return this.refresh();
  }

  logout(): void {
    this.clear();
    this.router.navigate(['/login']);
  }

  has(permission: string): boolean {
    return this.user()?.permissions.includes(permission) ?? false;
  }

  hasRole(role: string): boolean {
    return this.user()?.roles.includes(role) ?? false;
  }

  private apply(r: TokenResponse): void {
    this.accessToken.set(r.accessToken);
    this.user.set(r.user);
    sessionStorage.setItem(AuthService.REFRESH_KEY, r.refreshToken);
  }

  private clear(): void {
    this.accessToken.set(null);
    this.user.set(null);
    sessionStorage.removeItem(AuthService.REFRESH_KEY);
  }
}
