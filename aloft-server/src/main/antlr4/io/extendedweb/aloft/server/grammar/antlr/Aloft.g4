/*
 * Aloft Language Grammar (ANTLR4)
 *
 * Grounded in aloft-server/fake-project and designed for full-stack
 * single-codebase compilation (universal classes, components,
 * pages, routes, models, queries, callables, and extensible ::module blocks).
 */
grammar Aloft;

// ============================================================================
// Root & Top-Level Declarations
// ============================================================================

r
    : syntax* EOF
    ;

syntax
    : source
    | project
    | routes
    | page
    | component
    | element
    | theme
    | model
    | class_decl
    | callable
    | query
    | module
    | extension_block
    | static_listener
    | slot
    | update
    | constructor
    | function
    | property
    | declare_variable
    | STATEMENT_END
    ;

source
    : SOURCE_KEYWORD (string | path) STATEMENT_END?
    ;

project
    : PROJECT_KEYWORD var_name curly_block STATEMENT_END?
    ;

routes
    : ROUTES_KEYWORD routes_name (THROUGH_KEYWORD middleware_list)? curly_block STATEMENT_END?
    ;

routes_name
    : DEFAULT_KEYWORD
    | path
    | var_name
    ;

middleware_list
    : var_name (COMMA var_name)*
    ;

page
    : PAGE_KEYWORD var_name (THROUGH_KEYWORD middleware_list)? curly_block STATEMENT_END?
    ;

component
    : COMPONENT_KEYWORD var_name (IS_KEYWORD LAYOUT_KEYWORD)? curly_block STATEMENT_END?
    ;

element
    : ELEMENT_KEYWORD var_name (EXTENDS_KEYWORD var_name)? curly_block STATEMENT_END?
    ;

theme
    : THEME_KEYWORD var_name (EXTENDS_KEYWORD var_name)? curly_block STATEMENT_END?
    ;

model
    : MODEL_KEYWORD model_name curly_block STATEMENT_END?
    ;

model_name
    : var_name (AT var_name)?
    ;

class_decl
    : CLASS_KEYWORD var_name (EXTENDS_KEYWORD var_name)? curly_block STATEMENT_END?
    ;

callable
    : (CALLABLE_DECL_KEYWORD | CALLABLE_KEYWORD) callable_name (THROUGH_KEYWORD middleware_list)? curly_block STATEMENT_END?
    ;

callable_name
    : path
    | var_name
    ;

module
    : MODULE_KEYWORD var_name curly_block? STATEMENT_END?
    ;

/**
 * Extensible module-defined top-level blocks such as ::ws or ::secapi.
 */
extension_block
    : STATIC_ACCESS var_name var_name (THROUGH_KEYWORD middleware_list)? curly_block STATEMENT_END?
    ;

query
    : QUERY_KEYWORD model_name param_decl_list? curly_block STATEMENT_END?
    | QUERY_KEYWORD param_decl_list curly_block STATEMENT_END?
    | QUERY_KEYWORD curly_block STATEMENT_END?
    ;

curly_block
    : OPEN_BRACKETS syntax* CLOSE_BRACKETS
    ;

// ============================================================================
// Properties & Component Trees
// ============================================================================

property
    : property_name COLON property_value STATEMENT_END?
    ;

property_name
    : var_name
    | var_type_keyword
    | REPEAT_KEYWORD
    ;

property_value
    : component_tree
    | array
    | object_literal
    | DEFAULT_KEYWORD
    | path
    | STAR
    | expression
    ;

component_tree
    : var_name OPEN_PARENTHESES component_tree_args? CLOSE_PARENTHESES
    ;

component_tree_args
    : component_tree_arg (COMMA component_tree_arg)* COMMA?
    ;

component_tree_arg
    : property
    | html_element
    | expression
    ;

array
    : OPEN_BRACES (property_value (COMMA property_value)* COMMA?)? CLOSE_BRACES
    ;

object_literal
    : OPEN_BRACKETS (object_entry (COMMA object_entry)* COMMA?)? CLOSE_BRACKETS
    ;

object_entry
    : (property_name | string) COLON property_value
    ;

// ============================================================================
// Variables & Types
// ============================================================================

declare_variable
    : variable var_options* (EQUALS (query | component_tree | array | object_literal | expression))? STATEMENT_END?
    ;

variable
    : private_named_multiple var_type?
    | var_access? var_names column_alias? var_type?
    ;

column_alias
    : var_name
    ;

var_names
    : var_name (COMMA var_name)*
    ;

private_named_multiple
    : var_access? OPEN_PARENTHESES var_names CLOSE_PARENTHESES
    ;

var_access
    : required_field static_field?
    | static_field required_field?
    ;

required_field
    : STAR
    ;

static_field
    : STATIC_ACCESS
    ;

var_options
    : GET_KEYWORD
    | SET_KEYWORD
    | NONE_KEYWORD
    ;

var_type
    : var_type_base ARRAY_TYPE_SUFFIX?
    ;

var_type_base
    : TIME_TYPE (OPEN_PARENTHESES string CLOSE_PARENTHESES)?
    | var_type_keyword
    | var_name
    ;

var_type_keyword
    : STRING_TYPE
    | INT_TYPE
    | INTEGER_TYPE
    | DECIMAL_TYPE
    | FLOAT_TYPE
    | NUMBER_TYPE
    | BOOL_TYPE
    | BOOLEAN_TYPE
    | DYNAMIC_TYPE
    | FUNCTION_TYPE
    | LIST_TYPE
    | MAP_TYPE
    ;

// ============================================================================
// Functions, Slots, Updates & Constructors
// ============================================================================

update
    : update_declaration function_curly_block STATEMENT_END?
    ;

update_declaration
    : (STATIC_UPDATE_KEYWORD | UPDATE_KEYWORD STATIC_ACCESS?) name_declaration var_args
    ;

/**
 * Reactive callback triggered whenever a static model or component variable changes,
 * e.g. {@code on User::name(next, prev) { ... }} or {@code on ::name(next, prev) { ... }}.
 */
static_listener
    : ON_KEYWORD (var_name STATIC_ACCESS var_name | STATIC_ACCESS var_name) var_args? function_curly_block STATEMENT_END?
    ;

slot
    : slot_declaration function_curly_block STATEMENT_END?
    ;

slot_declaration
    : SLOT_KEYWORD name_declaration var_args
    ;

constructor
    : CONSTRUCTOR_KEYWORD var_name? var_args? function_curly_block STATEMENT_END?
    ;

function
    : function_declaration function_curly_block STATEMENT_END?
    ;

function_declaration
    : function_types STATIC_ACCESS? name_declaration var_args
    | STATIC_ACCESS? name_declaration var_args
    ;

callable_return_type
    : var_name CALLABLE_DECL_KEYWORD
    | CALLABLE_KEYWORD
    ;

function_types
    : VOID_TYPE
    | callable_return_type
    | var_type
    ;

name_declaration
    : private_named
    | var_name
    ;

private_named
    : OPEN_PARENTHESES var_name CLOSE_PARENTHESES
    ;

var_args
    : OPEN_PARENTHESES param_decl_items? CLOSE_PARENTHESES
    ;

param_decl_list
    : OPEN_PARENTHESES param_decl_items? CLOSE_PARENTHESES
    ;

param_decl_items
    : param_decl (COMMA param_decl)* (COMMA rest_param)?
    | rest_param
    ;

param_decl
    : (var_name | html_element) var_type? (EQUALS expression)?
    ;

rest_param
    : VARIABLE_ARGS var_name var_type?
    ;

// ============================================================================
// Function Bodies & Statements
// ============================================================================

function_curly_block
    : OPEN_BRACKETS function_syntax* CLOSE_BRACKETS
    ;

function_syntax
    : if_statement
    | loop_statement
    | switch_statement
    | return_statement
    | goto_statement
    | break_statement
    | continue_statement
    | query
    | assign_variable
    | expression_statement
    | declare_variable
    | STATEMENT_END
    ;

if_statement
    : IF_KEYWORD condition_expr function_curly_block
      (ELSE_KEYWORD IF_KEYWORD condition_expr function_curly_block | ELSEIF_KEYWORD condition_expr function_curly_block)*
      (ELSE_KEYWORD function_curly_block)?
    ;

condition_expr
    : OPEN_PARENTHESES expression CLOSE_PARENTHESES
    | expression
    ;

loop_statement
    : REPEAT_KEYWORD THROUGH_KEYWORD expression AS_KEYWORD var_name function_curly_block
    | REPEAT_KEYWORD UNTIL_KEYWORD condition_expr (FROM_KEYWORD expression)? function_curly_block
    | REPEAT_KEYWORD WHILE_KEYWORD condition_expr function_curly_block
    ;

switch_statement
    : SWITCH_KEYWORD OPEN_PARENTHESES expression CLOSE_PARENTHESES OPEN_BRACKETS switch_case* switch_default? CLOSE_BRACKETS
    ;

switch_case
    : CASE_KEYWORD (NOT? ISSET_KEYWORD | expression) COLON function_syntax*
    ;

switch_default
    : DEFAULT_KEYWORD COLON function_syntax*
    ;

return_statement
    : RETURN_KEYWORD (query | component_tree | array | object_literal | expression)? STATEMENT_END?
    ;

goto_statement
    : GOTO_KEYWORD (string | path | expression) STATEMENT_END?
    ;

break_statement
    : BREAK_KEYWORD STATEMENT_END?
    ;

continue_statement
    : CONTINUE_KEYWORD STATEMENT_END?
    ;

assign_variable
    : assignable assign_op (query | component_tree | array | object_literal | expression) STATEMENT_END?
    ;

assignable
    : (var_name | html_element) (DOT var_name | ARROW var_name | OPEN_BRACES expression CLOSE_BRACES)*
    ;

assign_op
    : EQUALS
    | PLUS_EQ
    | MINUS_EQ
    | STAR_EQ
    | DIV_EQ
    | MOD_EQ
    ;

expression_statement
    : expression STATEMENT_END?
    ;

// ============================================================================
// Expressions (Full Left-Recursive Precedence Ladder)
// ============================================================================

expression
    : expression OPEN_PARENTHESES arg_list? CLOSE_PARENTHESES                      # CallExpr
    | expression OPEN_BRACES expression CLOSE_BRACES                               # IndexExpr
    | expression (DOT | ARROW) var_name                                            # MemberExpr
    | expression STATIC_ACCESS var_name                                            # StaticMemberExpr
    | expression (INC | DEC)                                                       # PostfixExpr
    | (NOT | MINUS | PLUS | INC | DEC) expression                                  # UnaryExpr
    | NOT? (ISSET_KEYWORD | EMPTY_KEYWORD) OPEN_PARENTHESES expression CLOSE_PARENTHESES # IssetCallExpr
    | expression NOT? (ISSET_KEYWORD | EMPTY_KEYWORD)                              # PostfixIssetExpr
    | NEW_KEYWORD var_name OPEN_PARENTHESES arg_list? CLOSE_PARENTHESES            # NewExpr
    | expression (STAR | DIV | MOD) expression                                     # MultiplicativeExpr
    | expression (PLUS | MINUS) expression                                         # AdditiveExpr
    | expression (LT | LTE | GT | GTE) expression                                  # RelationalExpr
    | expression (EQ_EQ | NOT_EQ | EQ_EQ_EQ | NOT_EQ_EQ) expression                # EqualityExpr
    | expression AND expression                                                    # LogicalAndExpr
    | expression OR expression                                                     # LogicalOrExpr
    | <assoc=right> expression QUESTION expression COLON expression                # TernaryExpr
    | primary                                                                      # PrimaryExpr
    ;

primary
    : OPEN_PARENTHESES expression CLOSE_PARENTHESES
    | literal
    | html_element
    | array
    | var_name
    ;

arg_list
    : arg_item (COMMA arg_item)* COMMA?
    ;

arg_item
    : property
    | VARIABLE_ARGS expression
    | object_literal
    | component_tree
    | expression
    ;

// ============================================================================
// Literals, Paths & Identifiers
// ============================================================================

literal
    : number
    | string
    | bool_literal
    | NULL_VALUE
    ;

bool_literal
    : TRUE_VALUE
    | FALSE_VALUE
    ;

number
    : DECIMALS
    | DIGITS
    ;

string
    : DOUBLE_QUOTED_STRING
    | SINGLE_QUOTED_STRING
    ;

html_element
    : HTML_ELEMENT
    ;

/**
 * Supports rooted (^/...), absolute (/...), relative (./..., ../...),
 * and slash-delimited resource paths (api/user, /users/:id, /users/{id}, /files/*).
 */
path
    : PATH_ROOT path_segments?
    | REL_PARENT_PATH path_segments?
    | REL_SELF_PATH path_segments?
    | DIV path_segments?
    | path_segment (DIV path_segment)+
    ;

path_segments
    : path_segment (DIV path_segment)* DIV?
    ;

path_segment
    : STAR
    | COLON var_name
    | OPEN_BRACKETS var_name CLOSE_BRACKETS
    | path_atom ((MINUS | DOT) path_atom)*
    ;

path_atom
    : IDENTIFIER
    | DIGITS
    | DECIMALS
    ;

var_name
    : IDENTIFIER
    | contextual_keyword
    ;

/**
 * Keywords that remain valid as identifiers (e.g., `from: my_table`, `method: get`)
 * without introducing parser ambiguity. Note: `default` is a reserved keyword.
 */
contextual_keyword
    : FROM_KEYWORD
    | AS_KEYWORD
    | THROUGH_KEYWORD
    | IS_KEYWORD
    | LAYOUT_KEYWORD
    | GET_KEYWORD
    | SET_KEYWORD
    | NONE_KEYWORD
    | MODULE_KEYWORD
    | THEME_KEYWORD
    | ELEMENT_KEYWORD
    | COMPONENT_KEYWORD
    | MODEL_KEYWORD
    | QUERY_KEYWORD
    | CALLABLE_KEYWORD
    | SLOT_KEYWORD
    | UPDATE_KEYWORD
    | CONSTRUCTOR_KEYWORD
    | SOURCE_KEYWORD
    | ON_KEYWORD
    ;

// ============================================================================
// Lexer Rules (Keywords ALWAYS before IDENTIFIER!)
// ============================================================================

// Top-level ::prefixed singleton & static declarations
PROJECT_KEYWORD       : '::project' ;
ROUTES_KEYWORD        : '::routes' ;
PAGE_KEYWORD          : '::page' ;
CALLABLE_DECL_KEYWORD : '::callable' ;
STATIC_UPDATE_KEYWORD : '::update' ;

// Structural keywords
SOURCE_KEYWORD      : 'source' ;
MODULE_KEYWORD      : 'module' ;
THEME_KEYWORD       : 'theme' ;
ELEMENT_KEYWORD     : 'element' ;
COMPONENT_KEYWORD   : 'component' ;
MODEL_KEYWORD       : 'model' ;
CLASS_KEYWORD       : 'class' ;
EXTENDS_KEYWORD     : 'extends' ;
CALLABLE_KEYWORD    : 'callable' ;
QUERY_KEYWORD       : 'query' ;
CONSTRUCTOR_KEYWORD : 'create' ;
UPDATE_KEYWORD      : 'update' ;
SLOT_KEYWORD        : 'slot' ;
ON_KEYWORD          : 'on' ;
THROUGH_KEYWORD     : 'through' ;
IS_KEYWORD          : 'is' ;
LAYOUT_KEYWORD      : 'layout' ;
NEW_KEYWORD         : 'new' ;

// Control flow keywords
IF_KEYWORD          : 'if' ;
ELSEIF_KEYWORD      : 'elseif' ;
ELSE_KEYWORD        : 'else' ;
REPEAT_KEYWORD      : 'repeat' ;
WHILE_KEYWORD       : 'while' ;
UNTIL_KEYWORD       : 'until' ;
FROM_KEYWORD        : 'from' ;
AS_KEYWORD          : 'as' ;
SWITCH_KEYWORD      : 'switch' ;
CASE_KEYWORD        : 'case' ;
DEFAULT_KEYWORD     : 'default' ;
RETURN_KEYWORD      : 'return' ;
GOTO_KEYWORD        : 'goto' ;
BREAK_KEYWORD       : 'break' ;
CONTINUE_KEYWORD    : 'continue' ;
ISSET_KEYWORD       : 'isset' ;
EMPTY_KEYWORD       : 'empty' ;

// Variable accessor options
GET_KEYWORD         : 'get' ;
SET_KEYWORD         : 'set' ;
NONE_KEYWORD        : 'none' ;

// Built-in types
VOID_TYPE           : 'void' ;
STRING_TYPE         : 'string' ;
INTEGER_TYPE        : 'integer' ;
INT_TYPE            : 'int' ;
DECIMAL_TYPE        : 'decimal' ;
FLOAT_TYPE          : 'float' ;
NUMBER_TYPE         : 'number' ;
BOOLEAN_TYPE        : 'boolean' ;
BOOL_TYPE           : 'bool' ;
DYNAMIC_TYPE        : 'dynamic' ;
FUNCTION_TYPE       : 'function' ;
TIME_TYPE           : 'time' ;
LIST_TYPE           : 'list' ;
MAP_TYPE            : 'map' ;

// Literals
TRUE_VALUE          : 'true' ;
FALSE_VALUE         : 'false' ;
NULL_VALUE          : 'null' ;

// Multi-char operators & path prefixes (longest-match before single-char)
ARRAY_TYPE_SUFFIX   : '[]' ;
VARIABLE_ARGS       : '...' ;
STATIC_ACCESS       : '::' ;
ARROW               : '->' ;
PATH_ROOT           : '^/' ;
REL_PARENT_PATH     : '../' ;
REL_SELF_PATH       : './' ;
EQ_EQ_EQ            : '===' ;
NOT_EQ_EQ           : '!==' ;
EQ_EQ               : '==' ;
NOT_EQ              : '!=' ;
LTE                 : '<=' ;
GTE                 : '>=' ;
AND                 : '&&' ;
OR                  : '||' ;
PLUS_EQ             : '+=' ;
MINUS_EQ            : '-=' ;
STAR_EQ             : '*=' ;
DIV_EQ              : '/=' ;
MOD_EQ              : '%=' ;
INC                 : '++' ;
DEC                 : '--' ;

// Single-char operators & punctuation
EQUALS              : '=' ;
LT                  : '<' ;
GT                  : '>' ;
NOT                 : '!' ;
PLUS                : '+' ;
MINUS               : '-' ;
STAR                : '*' ;
DIV                 : '/' ;
MOD                 : '%' ;
QUESTION            : '?' ;
COLON               : ':' ;
DOT                 : '.' ;
COMMA               : ',' ;
AT                  : '@' ;
OPEN_PARENTHESES    : '(' ;
CLOSE_PARENTHESES   : ')' ;
OPEN_BRACKETS       : '{' ;
CLOSE_BRACKETS      : '}' ;
OPEN_BRACES         : '[' ;
CLOSE_BRACES        : ']' ;
STATEMENT_END       : ';' ;

// Literals & Identifiers
DOUBLE_QUOTED_STRING : '"' ( '\\' . | ~["\\\r\n] )* '"' ;
SINGLE_QUOTED_STRING : '\'' ( '\\' . | ~['\\\r\n] )* '\'' ;
HTML_ELEMENT        : '#' [a-zA-Z0-9_-]+ ;
DECIMALS            : [0-9]+ '.' [0-9]+ ;
DIGITS              : [0-9]+ ;
IDENTIFIER          : [a-zA-Z_][a-zA-Z0-9_]* ;

// Hidden channels (comments & whitespace)
BC                  : '/*' .*? '*/' -> channel(HIDDEN) ;
LC                  : '//' ~[\r\n]* -> channel(HIDDEN) ;
WS                  : [ \t\r\n\f]+ -> channel(HIDDEN) ;
