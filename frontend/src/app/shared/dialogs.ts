import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Observable } from 'rxjs';
import { TranslatePipe } from '../core/preferences';

export interface PromptData { title: string; message?: string; label?: string; value?: string; required?: boolean; confirmText?: string; }

/** Универсальный диалог подтверждения / ввода текста (комментарий, причина отмены и т.п.). */
@Component({
    imports: [TranslatePipe, MatDialogModule, MatButtonModule, MatFormFieldModule, MatInputModule, FormsModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>
      @if (data.message) { <p>{{ data.message }}</p> }
      @if (data.label) {
        <mat-form-field class="full">
          <mat-label>{{ data.label }}</mat-label>
          <textarea matInput rows="3" [(ngModel)]="value" maxlength="1000"></textarea>
        </mat-form-field>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="data.required && !value.trim()" (click)="ref.close(value)">
        {{ data.confirmText ?? 'OK' }}
      </button>
    </mat-dialog-actions>`
})
export class PromptDialogComponent {
  readonly data = inject<PromptData>(MAT_DIALOG_DATA);
  readonly ref = inject(MatDialogRef<PromptDialogComponent, string>);
  value = this.data.value ?? '';
}

/** Открыть диалог; результат — введённый текст или undefined при отмене. */
export function prompt(dialog: MatDialog, data: PromptData): Observable<string | undefined> {
  return dialog.open(PromptDialogComponent, { data, width: '480px' }).afterClosed();
}
