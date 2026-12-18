import { AsyncPipe } from '@angular/common';
import { Component, inject, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../auth/auth.service';

@Component({
  selector: 'app-application-shell',
  imports: [AsyncPipe, RouterLink, RouterLinkActive],
  templateUrl: './application-shell.html',
  styleUrl: './application-shell.css',
})
export class ApplicationShell {
  readonly auth = inject(AuthService);
  readonly contentLabel = input('Conteúdo principal');
}
