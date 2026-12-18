import { Component, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

@Component({
  selector: 'app-application-shell',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './application-shell.html',
  styleUrl: './application-shell.css',
})
export class ApplicationShell {
  readonly contentLabel = input('Conteúdo principal');
}
