import { describe, expect, it } from "vitest";
import { cepValido, cpfValido, emailValido, mascaraCep, mascaraCpf, mascaraTelefone, telefoneValido } from "@/lib/validacao";

describe("validação de formulário", () => {
  it("valida CPF pelos dígitos verificadores", () => {
    expect(cpfValido("529.982.247-25")).toBe(true);
    expect(cpfValido("52998224725")).toBe(true);
    expect(cpfValido("529.982.247-24")).toBe(false);
    expect(cpfValido("111.111.111-11")).toBe(false);
    expect(cpfValido("123")).toBe(false);
  });
  it("valida CEP, e-mail e telefone", () => {
    expect(cepValido("01310-100")).toBe(true);
    expect(cepValido("0131")).toBe(false);
    expect(emailValido("ana@loja.com.br")).toBe(true);
    expect(emailValido("ana@loja")).toBe(false);
    expect(telefoneValido("(11) 98765-4321")).toBe(true);
    expect(telefoneValido("(11) 8765-4321")).toBe(true);
    expect(telefoneValido("98765")).toBe(false);
  });
  it("aplica máscaras sem passar do tamanho", () => {
    expect(mascaraCpf("52998224725999")).toBe("529.982.247-25");
    expect(mascaraCep("01310100")).toBe("01310-100");
    expect(mascaraTelefone("11987654321")).toBe("(11) 98765-4321");
    expect(mascaraTelefone("1187654321")).toBe("(11) 8765-4321");
    expect(mascaraTelefone("11")).toBe("11");
  });
});
