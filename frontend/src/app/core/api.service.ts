import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams, HttpResponse } from '@angular/common/http';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable } from 'rxjs';

type Params = Record<string, string | number | boolean | null | undefined>;

/** Тонкая обёртка над HttpClient: базовый путь /api, параметры без пустых значений, уведомления. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly snack = inject(MatSnackBar);

  get<T>(path: string, params?: Params): Observable<T> {
    return this.http.get<T>('/api' + path, { params: this.params(params) });
  }

  post<T>(path: string, body: unknown = {}, params?: Params): Observable<T> {
    return this.http.post<T>('/api' + path, body, { params: this.params(params) });
  }

  put<T>(path: string, body: unknown): Observable<T> {
    return this.http.put<T>('/api' + path, body);
  }

  patch<T>(path: string, body: unknown): Observable<T> {
    return this.http.patch<T>('/api' + path, body);
  }

  delete<T>(path: string): Observable<T> {
    return this.http.delete<T>('/api' + path);
  }

  upload<T>(path: string, file: File): Observable<T> {
    const form = new FormData();
    form.append('file', file, file.name);
    return this.http.post<T>('/api' + path, form);
  }

  /** Скачивание файла (PDF/XLSX) с именем из заголовка Content-Disposition. */
  download(path: string, params?: Params): void {
    this.http.get('/api' + path, { params: this.params(params), responseType: 'blob', observe: 'response' })
      .subscribe({
        next: (res: HttpResponse<Blob>) => {
          const name = this.fileName(res.headers.get('Content-Disposition')) ?? 'report';
          const url = URL.createObjectURL(res.body!);
          const a = document.createElement('a');
          a.href = url;
          a.download = name;
          a.click();
          setTimeout(() => URL.revokeObjectURL(url), 1000);
        },
        error: async (e: HttpErrorResponse) => {
          let message = 'Не удалось сформировать файл';
          if (e.error instanceof Blob) {
            try { message = JSON.parse(await e.error.text()).message ?? message; } catch { /* не JSON */ }
          }
          this.error(message);
        }
      });
  }

  ok(message: string): void {
    this.snack.open(message, 'OK', { duration: 3000 });
  }

  error(message: string): void {
    this.snack.open(message, 'Закрыть', { duration: 7000, panelClass: 'snack-error' });
  }

  /** Сообщение об ошибке из ответа API (формат ErrorResponse). */
  fail = (e: HttpErrorResponse): void => {
    const body = e.error;
    let message = body?.message ?? (e.status === 0 ? 'Сервер недоступен' : `Ошибка ${e.status}`);
    if (body?.fieldErrors && Object.keys(body.fieldErrors).length) {
      message += ': ' + Object.entries(body.fieldErrors).map(([k, v]) => `${k} — ${v}`).join('; ');
    }
    this.error(message);
  };

  private params(p?: Params): HttpParams {
    let hp = new HttpParams();
    Object.entries(p ?? {}).forEach(([k, v]) => {
      if (v !== null && v !== undefined && v !== '') {
        hp = hp.set(k, String(v));
      }
    });
    return hp;
  }

  private fileName(header: string | null): string | null {
    if (!header) {
      return null;
    }
    const star = /filename\*=UTF-8''([^;]+)/i.exec(header);
    if (star) {
      return decodeURIComponent(star[1]);
    }
    const plain = /filename="?([^";]+)"?/i.exec(header);
    return plain ? plain[1] : null;
  }
}
