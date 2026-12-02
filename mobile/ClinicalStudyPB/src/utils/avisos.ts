// Aviso de uma tela para a anterior (T126): o formulário de reagendamento deixa "Pedido enviado..." para o detalhe
// da visita mostrar quando o foco voltar. Guarda uma única mensagem, lida uma vez.
let pendente: string | null = null;

export function publicarAviso(mensagem: string): void {
  pendente = mensagem;
}

export function consumirAviso(): string | null {
  const mensagem = pendente;
  pendente = null;
  return mensagem;
}
