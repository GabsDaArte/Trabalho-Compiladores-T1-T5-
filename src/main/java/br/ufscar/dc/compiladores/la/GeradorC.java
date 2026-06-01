package br.ufscar.dc.compiladores.la;

public class GeradorC extends LAParserBaseVisitor<Void> {

    public StringBuilder saida = new StringBuilder();
    public TabelaDeSimbolos tabela = new TabelaDeSimbolos();
    public StringBuilder funcoes = new StringBuilder();

    // Mapeamento principal do algoritmo
    @Override
    public Void visitPrograma(LAParser.ProgramaContext ctx) {
        saida.append("#include <stdio.h>\n");
        saida.append("#include <stdlib.h>\n");
        saida.append("#include <string.h>\n\n");


        // gera funções e procedimentos
        visit(ctx.declaracoes());

        // coloca funções antes da main
        saida.append(funcoes);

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

        String condicao =
                traduzExpressao(
                        ctx.expressao().getText()
                );

        saida.append("    if (")
                .append(condicao)
                .append(") {\n");

        int qtdCmds = ctx.cmd().size();

        for (int i = 0; i < qtdCmds; i++) {
            visit(ctx.cmd(i));
        }

        if (ctx.T_SENAO() != null) {

            saida.append("    } else {\n");

            int metade = qtdCmds / 2;

            for (int i = metade; i < qtdCmds; i++) {
                visit(ctx.cmd(i));
            }
        }

        saida.append("    }\n");

        return null;
    }

    @Override
    public Void visitCmdEnquanto(LAParser.CmdEnquantoContext ctx) {
        // 1: Obter a expressão e traduzir os operadores lógicos/relacionais para a sintaxe do C.
        // 2: Gerar o "while (...) {\n" na variável 'saida'.
        // 3: Percorrer e visitar todos os comandos dentro do laço enquanto.
        // 4: Fechar a chave "}\n".

        String condicao =
                traduzExpressao(
                        ctx.expressao().getText()
                );

        saida.append("    while (")
                .append(condicao)
                .append(") {\n");

        for (var cmd : ctx.cmd()) {
            visit(cmd);
        }

        saida.append("    }\n");

        return null;
    }


    @Override
    public Void visitCmdPara(LAParser.CmdParaContext ctx) {
        // 1: Obter o nome da variável de controle (ex: 'i').
        // 2: Obter a expressão aritmética de INÍCIO e a de FIM.
        // 3: Montar a estrutura do for em C: "for (var = inicio; var <= fim; var++) {\n"
        // 4: Visitar os comandos de dentro do laço.
        // 5: Fechar a chave do for.
        String var = ctx.IDENT().getText();

        String inicio = ctx.exp_aritmetica(0).getText();

        String fim = ctx.exp_aritmetica(1).getText();

        saida.append("    for (")
                .append(var)
                .append(" = ")
                .append(inicio)
                .append("; ")
                .append(var)
                .append(" <= ")
                .append(fim)
                .append("; ")
                .append(var)
                .append("++) {\n");

        for (var cmd : ctx.cmd()) {
            visit(cmd);
        }

        saida.append("    }\n");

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


        String expressao =
                ctx.exp_aritmetica().getText();

        saida.append("    switch (")
                .append(expressao)
                .append(") {\n");

        for (var item :
                ctx.selecao().item_selecao()) {

            for (var intervalo :
                    item.constantes().numero_intervalo()) {

                int inicio =
                        Integer.parseInt(
                                intervalo.NUM_INT(0).getText()
                        );

                int fim = inicio;

                if (intervalo.NUM_INT().size() > 1) {

                    fim =
                            Integer.parseInt(
                                    intervalo.NUM_INT(1).getText()
                            );
                }

                for (int i = inicio;
                     i <= fim;
                     i++) {

                    saida.append("        case ")
                            .append(i)
                            .append(":\n");
                }
            }

            for (var cmd :
                    item.cmd()) {

                visit(cmd);
            }

            saida.append("            break;\n");
        }

        if (ctx.T_SENAO() != null) {

            saida.append("        default:\n");

            int totalCmds =
                    ctx.cmd().size();

            for (int i = 0;
                 i < totalCmds;
                 i++) {

                visit(ctx.cmd(i));
            }

            saida.append("            break;\n");
        }

        saida.append("    }\n");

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


        String nome = ctx.IDENT().getText();

        String tipoRetorno;

        if (ctx.T_FUNCAO() != null) {

            String tipoLA =
                    ctx.tipo_estendido().getText();

            switch (tipoLA) {

                case "inteiro":
                    tipoRetorno = "int";
                    break;

                case "real":
                    tipoRetorno = "float";
                    break;

                case "literal":
                    tipoRetorno = "char*";
                    break;

                case "logico":
                    tipoRetorno = "int";
                    break;

                default:
                    tipoRetorno = "void";
            }

        } else {
            tipoRetorno = "void";
        }

        saida.append("\n");
        saida.append(tipoRetorno)
                .append(" ")
                .append(nome)
                .append("(");

        if (ctx.parametros() != null) {

            boolean primeiro = true;

            for (var parametro :
                    ctx.parametros().parametro()) {

                String tipoLA =
                        parametro.tipo_estendido().getText();

                String tipoC;

                switch (tipoLA) {

                    case "inteiro":
                        tipoC = "int";
                        break;

                    case "real":
                        tipoC = "float";
                        break;

                    case "literal":
                        tipoC = "char*";
                        break;

                    case "logico":
                        tipoC = "int";
                        break;

                    default:
                        tipoC = "int";
                }

                for (var id :
                        parametro.identificador()) {

                    if (!primeiro) {
                        saida.append(", ");
                    }

                    saida.append(tipoC)
                            .append(" ")
                            .append(id.getText());

                    primeiro = false;
                }
            }
        }

        saida.append(") {\n");

        for (var decl :
                ctx.declaracao_local()) {

            visit(decl);
        }

        for (var cmd :
                ctx.cmd()) {

            visit(cmd);
        }

        saida.append("}\n\n");




        return null;
    }

    @Override
    public Void visitCmdChamada(LAParser.CmdChamadaContext ctx) {
        // 1: Obter o nome da função que está sendo chamada.
        // 2: Gerar a chamada: "nome_funcao("
        // 3: Percorrer as expressões passadas como argumento e concatená-las separadas por vírgula.
        // 4: Fechar os parênteses e colocar ponto e vírgula: ");\n"

        saida.append("    ")
                .append(ctx.IDENT().getText())
                .append("(");

        for (int i = 0;
             i < ctx.expressao().size();
             i++) {

            if (i > 0) {
                saida.append(", ");
            }

            saida.append(
                    ctx.expressao(i).getText()
            );
        }

        saida.append(");\n");

        return null;
    }

    @Override
    public Void visitCmdRetorne(LAParser.CmdRetorneContext ctx) {
        // 1: Obter o texto da expressão que está sendo retornada.
        // 2: Gerar o comando em C: "return expressao;\n".

        saida.append("    return ")
                .append(
                        ctx.expressao().getText()
                )
                .append(";\n");

        return null;
    }

    // Funções auxiliares para tipagem
    private String traduzExpressao(String expr) {

        expr = expr.replace("<>", "!=");

        expr = expr.replaceAll("(?<![<>!])=(?!=)", "==");

        expr = expr.replace(" e ", " && ");
        expr = expr.replace(" ou ", " || ");
        expr = expr.replace("nao ", "!");

        return expr;
    }
    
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