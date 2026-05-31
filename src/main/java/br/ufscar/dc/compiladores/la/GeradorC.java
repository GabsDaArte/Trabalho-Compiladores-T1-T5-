package br.ufscar.dc.compiladores.la;

public class GeradorC extends LAParserBaseVisitor<Void> {

    public StringBuilder saida = new StringBuilder();
    public TabelaDeSimbolos tabela = new TabelaDeSimbolos();

    // Mapeamento principal do algoritmo
    @Override
    public Void visitPrograma(LAParser.ProgramaContext ctx) {
        saida.append("#include <stdio.h>\n");
        saida.append("#include <stdlib.h>\n");
        saida.append("#include <string.h>\n\n");
        saida.append("int main() {\n");

        // Visita o corpo do algoritmo (declarações locais e comandos)
        visitCorpo(ctx.corpo());

        saida.append("\n    return 0;\n");
        saida.append("}\n");
        return null;
    }

    // Declaração de variáveis
    @Override
    public Void visitDeclaracao_local(LAParser.Declaracao_localContext ctx) {
        if (ctx.T_DECLARE() != null) {
            String tipoLA = ctx.variavel().tipo().getText();
            TabelaDeSimbolos.TipoLA tipo = getTipoLA(tipoLA);
            String tipoC = "";

            if (tipo == TabelaDeSimbolos.TipoLA.INTEIRO) tipoC = "int";
            else if (tipo == TabelaDeSimbolos.TipoLA.REAL) tipoC = "float";
            else if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) tipoC = "char";

            for (var identCtx : ctx.variavel().identificador()) {
                String nome = identCtx.getText();
                tabela.adicionar(nome, tipo, TabelaDeSimbolos.Categoria.VARIAVEL);

                if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) {
                    saida.append("    ").append(tipoC).append(" ").append(nome).append("[80];\n");
                } else {
                    saida.append("    ").append(tipoC).append(" ").append(nome).append(";\n");
                }
            }
        }
        return null;
    }

    // Comandos de I/O e atribuição
    @Override
    public Void visitCmdLeia(LAParser.CmdLeiaContext ctx) {
        for (var ident : ctx.identificador()) {
            String nome = ident.getText();
            TabelaDeSimbolos.TipoLA tipo = tabela.verificar(nome);

            if (tipo == TabelaDeSimbolos.TipoLA.INTEIRO) {
                saida.append("    scanf(\"%d\", &").append(nome).append(");\n");
            } else if (tipo == TabelaDeSimbolos.TipoLA.REAL) {
                saida.append("    scanf(\"%f\", &").append(nome).append(");\n");
            } else if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) {
                saida.append("    gets(").append(nome).append(");\n");
            }
        }
        return null;
    }

    @Override
    public Void visitCmdEscreva(LAParser.CmdEscrevaContext ctx) {
        for (var expr : ctx.expressao()) {
            String textoExpr = expr.getText();

            // Se for apenas uma string (ex: "Resultado: ")
            if (textoExpr.startsWith("\"")) {
                saida.append("    printf(").append(textoExpr).append(");\n");
            } else {
                // Se for variável ou expressão matemática, descobre a máscara correta
                TabelaDeSimbolos.TipoLA tipo = inferirTipoExpressao(expr);
                if (tipo == TabelaDeSimbolos.TipoLA.INTEIRO) {
                    saida.append("    printf(\"%d\", ").append(textoExpr).append(");\n");
                } else if (tipo == TabelaDeSimbolos.TipoLA.REAL) {
                    saida.append("    printf(\"%f\", ").append(textoExpr).append(");\n");
                } else if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) {
                    saida.append("    printf(\"%s\", ").append(textoExpr).append(");\n");
                }
            }
        }
        return null;
    }

    @Override
    public Void visitCmdAtribuicao(LAParser.CmdAtribuicaoContext ctx) {
        String nomeVar = ctx.identificador().getText();
        String expressao = ctx.expressao().getText();
        TabelaDeSimbolos.TipoLA tipo = tabela.verificar(nomeVar);

        // Strings em C não aceitam '=', exigem strcpy()
        if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) {
            saida.append("    strcpy(").append(nomeVar).append(", ").append(expressao).append(");\n");
        } else {
            saida.append("    ").append(nomeVar).append(" = ").append(expressao).append(";\n");
        }
        return null;
    }

    @Override
    public Void visitCmdSe(LAParser.CmdSeContext ctx) {
        // 1: Obter o texto da expressão do IF.
        // 2: Fazer um ".replace()" na string da expressão para traduzir os operadores de LA para C
        //         (Ex: "=" vira "==", "<>" vira "!=", "e" vira "&&", "ou" vira "||", "nao" vira "!").
        // 3: Gerar a abertura do IF no C (ex: saida.append("if (...) {\n"); )
        // 4: Visitar os comandos que ficam dentro do "entao".
        // 5: Verificar se a regra possui um "senao". Se sim, gerar o "else {\n" e visitar os comandos dele.
        // 6: Fechar a chave do IF "}\n".

        return null;
    }

    @Override
    public Void visitCmdEnquanto(LAParser.CmdEnquantoContext ctx) {
        // 1: Obter a expressão e traduzir os operadores lógicos/relacionais para a sintaxe do C.
        // 2: Gerar o "while (...) {\n" na variável 'saida'.
        // 3: Percorrer e visitar todos os comandos dentro do laço enquanto.
        // 4: Fechar a chave "}\n".

        return null;
    }

    @Override
    public Void visitCmdPara(LAParser.CmdParaContext ctx) {
        // 1: Obter o nome da variável de controle (ex: 'i').
        // 2: Obter a expressão aritmética de INÍCIO e a de FIM.
        // 3: Montar a estrutura do for em C: "for (var = inicio; var <= fim; var++) {\n"
        // 4: Visitar os comandos de dentro do laço.
        // 5: Fechar a chave do for.

        return null;
    }

    @Override
    public Void visitCmdCaso(LAParser.CmdCasoContext ctx) {
        // 1: Obter a expressão que está sendo avaliada no 'caso'.
        // 2: Gerar a abertura do switch: "switch (...) {\n".
        // 3: Fazer um laço para percorrer as seleções (item_selecao).
        //         Atenção: Em LA, pode ser um intervalo (ex: 1..5). Se for intervalo, gerar um "case" para cada número!
        // 4: Para cada case, visitar os comandos e adicionar um "break;\n" no final.
        // 5: Verificar se existe um comando "senao" (que funciona como o 'default' do switch em C) e visitá-lo.
        // 6: Fechar a chave do switch.

        return null;
    }

    @Override
    public Void visitDeclaracao_global(LAParser.Declaracao_globalContext ctx) {
        // ATENÇÃO: Em C, funções e procedimentos ficam ANTES da main().
        // Garanta que o texto gerado aqui seja colocado no local correto da string final.

        // 1: Verificar se é 'funcao' ou 'procedimento'.
        // 2: Se for funcao, mapear o tipo de retorno para C (inteiro->int, real->float, etc). Se for procedimento, é "void".
        // 3: Gerar a assinatura da função: "tipo_retorno nome_funcao("
        // 4: Percorrer os parâmetros e escrevê-los em C.
        //         Dica: Se o parâmetro tiver a palavra "var", é passagem por referência (precisa do '*' de ponteiro no C).
        // 5: Fechar os parênteses da assinatura e abrir a chave "{\n".
        // 6: Visitar as declarações locais da função.
        // 7: Visitar os comandos da função.
        // 8: Fechar a chave da função "}\n".

        return null;
    }

    @Override
    public Void visitCmdChamada(LAParser.CmdChamadaContext ctx) {
        // 1: Obter o nome da função que está sendo chamada.
        // 2: Gerar a chamada: "nome_funcao("
        // 3: Percorrer as expressões passadas como argumento e concatená-las separadas por vírgula.
        // 4: Fechar os parênteses e colocar ponto e vírgula: ");\n"

        return null;
    }

    @Override
    public Void visitCmdRetorne(LAParser.CmdRetorneContext ctx) {
        // 1: Obter o texto da expressão que está sendo retornada.
        // 2: Gerar o comando em C: "return expressao;\n".

        return null;
    }

    // Funções auxiliares para tipagem
    private TabelaDeSimbolos.TipoLA getTipoLA(String tipo) {
        switch (tipo) {
            case "inteiro": return TabelaDeSimbolos.TipoLA.INTEIRO;
            case "real":  return TabelaDeSimbolos.TipoLA.REAL;
            case "literal": return TabelaDeSimbolos.TipoLA.LITERAL;
            case "logico": return TabelaDeSimbolos.TipoLA.LOGICO;
            default: return TabelaDeSimbolos.TipoLA.INVALIDO;
        }
    }

    // Acha o tipo de uma expressão baseado na primeira variável
    private TabelaDeSimbolos.TipoLA inferirTipoExpressao(LAParser.ExpressaoContext ctx) {
        String texto = ctx.getText();
        if (texto.contains("\"")) return TabelaDeSimbolos.TipoLA.LITERAL;

        BuscarVariavelVisitor buscador = new BuscarVariavelVisitor();
        TabelaDeSimbolos.TipoLA tipoEncontrado = buscador.visit(ctx);
        if (tipoEncontrado != null) return tipoEncontrado;

        if (texto.contains(".")) return TabelaDeSimbolos.TipoLA.REAL;
        return TabelaDeSimbolos.TipoLA.INTEIRO;
    }

    // "Mini visitor" para achar variáveis pro printf
    private class BuscarVariavelVisitor extends LAParserBaseVisitor<TabelaDeSimbolos.TipoLA> {
        @Override
        public TabelaDeSimbolos.TipoLA visitIdentificador(LAParser.IdentificadorContext ctx) {
            return tabela.verificar(ctx.getText());
        }
        @Override
        protected TabelaDeSimbolos.TipoLA aggregateResult(TabelaDeSimbolos.TipoLA aggregate, TabelaDeSimbolos.TipoLA nextResult) {
            return nextResult != null ? nextResult : aggregate;
        }
    }
}