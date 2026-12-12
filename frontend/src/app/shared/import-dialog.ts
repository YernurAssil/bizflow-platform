import { Component, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ApiService } from '../core/api.service';
import { TranslatePipe } from '../core/preferences';

export interface ImportDialogData {
  /** Заголовок окна, например «Импорт товаров». */
  title: string;
  /** Путь API импорта без /api, например /products/import. */
  endpoint: string;
  /** Подсказка о колонках файла. */
  columns: string;
}

export interface ImportResult {
  total: number; created: number; updated: number; skipped: number; dryRun: boolean;
  errors: { line: number; message: string }[];
}

/**
 * Импорт справочника из CSV в два шага: проверка файла без сохранения (dryRun), затем загрузка.
 * Пользователь видит, сколько строк будет добавлено и обновлено и какие строки содержат ошибки,
 * до того как данные попадут в систему.
 */
@Component({
    imports: [MatDialogModule, MatButtonModule, MatIconModule, MatProgressBarModule, TranslatePipe],
    template: `
    <h2 mat-dialog-title>{{ data.title | t }}</h2>
    <mat-dialog-content class="body">
      @if (busy()) { <mat-progress-bar mode="indeterminate" /> }
      <ol class="steps">
        <li>{{ 'Скачайте шаблон, заполните его в Excel и сохраните как CSV (разделитель «;», UTF-8).' | t }}
          <button mat-button type="button" (click)="api.download(data.endpoint + '/template')">
            <mat-icon>download</mat-icon> {{ 'Скачать шаблон' | t }}
          </button>
        </li>
        <li>{{ 'Выберите файл и нажмите «Проверить» — данные ещё не сохраняются.' | t }}</li>
        <li>{{ 'Если всё верно, нажмите «Импортировать».' | t }}</li>
      </ol>
      <p class="small muted">{{ 'Колонки' | t }}: {{ data.columns }}</p>

      <label class="drop" [class.has]="file()" (dragover)="$event.preventDefault()" (drop)="drop($event)">
        <input type="file" accept=".csv,.txt,text/csv" (change)="pick($event)" hidden />
        <mat-icon>upload_file</mat-icon>
        <span>{{ file()?.name ?? ('Выбрать файл' | t) }}</span>
        @if (file(); as f) { <span class="small muted">{{ (f.size / 1024).toFixed(1) }} КБ</span> }
      </label>

      @if (result(); as r) {
        <div class="summary" [class.check]="r.dryRun">
          <div class="title">
            <mat-icon>{{ r.dryRun ? 'fact_check' : 'task_alt' }}</mat-icon>
            {{ (r.dryRun ? 'Результат проверки' : 'Импорт выполнен') | t }}
          </div>
          <div class="nums">
            <div><b>{{ r.total }}</b><span>{{ 'Строк в файле' | t }}</span></div>
            <div class="good"><b>{{ r.created }}</b><span>{{ (r.dryRun ? 'Будет добавлено' : 'Добавлено') | t }}</span></div>
            <div class="info"><b>{{ r.updated }}</b><span>{{ (r.dryRun ? 'Будет обновлено' : 'Обновлено') | t }}</span></div>
            <div [class.bad]="r.skipped > 0"><b>{{ r.skipped }}</b><span>{{ 'С ошибками' | t }}</span></div>
          </div>
          @if (r.errors.length) {
            <div class="errors">
              @for (e of r.errors; track $index) {
                <div><span class="line">{{ 'Строка' | t }} {{ e.line }}</span> {{ e.message }}</div>
              }
            </div>
            <p class="small muted">{{ 'Строки с ошибками будут пропущены, остальные загрузятся.' | t }}</p>
          }
        </div>
      }
      @if (error()) { <div class="error-box">{{ error() }}</div> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button [mat-dialog-close]="imported">{{ (imported ? 'Закрыть' : 'Отмена') | t }}</button>
      <button mat-stroked-button [disabled]="!file() || busy()" (click)="send(true)">
        <mat-icon>rule</mat-icon> {{ 'Проверить' | t }}
      </button>
      <button mat-flat-button color="primary" [disabled]="!file() || busy() || !checked()" (click)="send(false)">
        <mat-icon>upload</mat-icon> {{ 'Импортировать' | t }}
      </button>
    </mat-dialog-actions>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .body { overflow-x: hidden; }
    .steps { margin: 4px 0 8px; padding-left: 20px; line-height: 1.7; }
    .steps button { margin-left: 4px; }
    .drop { display: flex; gap: 10px; align-items: center; justify-content: center; padding: 20px; margin: 8px 0 12px;
      border: 2px dashed var(--bf-border-strong); border-radius: var(--bf-radius); cursor: pointer; color: var(--bf-muted); }
    .drop:hover, .drop.has { border-color: var(--bf-primary); color: var(--bf-primary); background: var(--bf-primary-soft); }
    .summary { border: 1px solid var(--bf-border); border-radius: var(--bf-radius); padding: 12px; }
    .summary.check { background: var(--bf-subtle); }
    .title { display: flex; gap: 8px; align-items: center; font-weight: 500; margin-bottom: 10px; }
    .nums { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; }
    .nums div { display: flex; flex-direction: column; }
    .nums b { font-size: 22px; font-weight: 500; }
    .nums span { font-size: 12px; color: var(--bf-muted); }
    .nums .good b { color: var(--bf-good); } .nums .info b { color: var(--bf-primary); } .nums .bad b { color: var(--bf-bad); }
    .errors { margin-top: 10px; max-height: 180px; overflow: auto; font-size: 13px; border-top: 1px solid var(--bf-divider); padding-top: 6px; }
    .errors div { padding: 3px 0; }
    .line { display: inline-block; min-width: 72px; color: var(--bf-bad); font-weight: 500; }
  `]
})
export class ImportDialogComponent {
  readonly data = inject<ImportDialogData>(MAT_DIALOG_DATA);
  readonly api = inject(ApiService);
  private readonly ref = inject(MatDialogRef<ImportDialogComponent, boolean>);

  readonly file = signal<File | null>(null);
  readonly result = signal<ImportResult | null>(null);
  readonly checked = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');
  imported = false;

  pick(event: Event): void {
    this.setFile((event.target as HTMLInputElement).files?.[0] ?? null);
  }

  drop(event: DragEvent): void {
    event.preventDefault();
    this.setFile(event.dataTransfer?.files?.[0] ?? null);
  }

  send(dryRun: boolean): void {
    const f = this.file();
    if (!f) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.upload<ImportResult>(`${this.data.endpoint}?dryRun=${dryRun}`, f).subscribe({
      next: r => {
        this.busy.set(false);
        this.result.set(r);
        this.checked.set(dryRun);
        if (!dryRun) {
          this.imported = true;
          this.file.set(null);
        }
      },
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        this.error.set(e.error?.message ?? 'Не удалось обработать файл');
      }
    });
  }

  private setFile(f: File | null): void {
    this.file.set(f);
    this.result.set(null);
    this.checked.set(false);
    this.error.set('');
    if (f && f.size > 2 * 1024 * 1024) {
      this.error.set('Файл больше 2 МБ');
      this.file.set(null);
    }
  }
}
